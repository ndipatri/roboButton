package com.ndipatri.iot.roboButton.utils.apis.particle

//import io.particle.android.sdk.cloud.exceptions.ParticleCloudException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.slices.RoboSliceProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.particle.android.sdk.cloud.ParticleCloudSDK
import io.particle.android.sdk.cloud.ParticleDevice
import io.particle.android.sdk.cloud.ParticleEvent
import io.particle.android.sdk.cloud.ParticleEventHandler
import io.realm.Realm
import kotlinx.coroutines.*
import org.joda.time.DateTime

class ParticleCloudHelper(private val context: Context) {

    private var auditHandler: Handler? = null
    private var auditRunnable: Runnable? = null

    init {
        auditHandler = Handler(Looper.getMainLooper())
    }

    private var initParticleCloudRequest: Deferred<Unit>? = null
    fun initParticleCloud(scope: CoroutineScope): Deferred<Unit> {

        if (null == initParticleCloudRequest) {
            initParticleCloudRequest = scope.async(context = Dispatchers.IO) {

                ParticleCloudSDK.init(context)
                // This gets converted to a token w/ refresh support so it does not expire.
                ParticleCloudSDK.getCloud().logIn(context.resources.getString(R.string.particlePhotonLogin), context.resources.getString(R.string.particlePhotonPassword))
                Log.d("Successfully logged into Particle cloud.")
            }
        }

        return initParticleCloudRequest as Deferred<Unit>
    }

    // Please be sure the passed Button is a DTO (detached) not DAO (attached to Realm)
    suspend fun updateButton(updatedButton: Button) {

        withContext(Dispatchers.IO) {

            initParticleCloud(this).await()

            ParticleCloudSDK.getCloud().getDevice(updatedButton.id)?.let { particleDevice ->

                Log.d("Updating particle device: '$particleDevice'...")

                val realm = Realm.getDefaultInstance()
                realm.use { realm ->
                    val oldButton = Button.getButtonById(realm, updatedButton.id)

                    if (null != oldButton) {

                        try {
                            val stateChanged = updatedButton.state != oldButton.state

                            // First we createOrUpdate information locally persisted.
                            realm.executeTransaction { realm1 ->
                                if (null != updatedButton.associatedBeacon) {
                                    val associatedBeacon = EddystoneBeacon.getBeaconById(realm1, updatedButton.associatedBeacon!!.hardwareAddress!!)
                                    if (null != associatedBeacon) {
                                        oldButton.associatedBeacon = associatedBeacon
                                    }
                                } else {
                                    oldButton.associatedBeacon = null
                                }
                                oldButton.isAutoMode = updatedButton.isAutoMode
                                oldButton.state = updatedButton.state

                                realm1.copyToRealmOrUpdate(oldButton)
                            }

                            if (stateChanged) {

                                // Check for 'pending' state changes. Need to transform these
                                // before sending to Particle Cloud... If the change
                                // actually succeeds, we'll get a notification and update
                                // our local persistence layer then
                                // (e.g. convert 'off_pending' to 'off')
                                var pendingState = false
                                if (updatedButton.state == ButtonState.on_pending.name) {
                                    updatedButton.state = ButtonState.on.name
                                    pendingState = true
                                } else if (updatedButton.state == ButtonState.off_pending.name) {
                                    updatedButton.state = ButtonState.off.name
                                    pendingState = true
                                }
                                val updatedButtonStateString = renderPayloadFromButton(updatedButton)

                                if (pendingState) {
                                    scheduleButtonTimeoutAudit()
                                }

                                Log.d("Executing remote Particle updateState function with: '$updatedButtonStateString'...")

                                // NJD TODO - hack alert - this is because i'm currently unable to send arguments
                                // in my function calls using ParticleDevice.callFunction().. So I temporarily
                                // created two functions in the Particle firmware...

                                // Uncomment when bug is figured out with  Particle CloudSDK
                                //var commandArgs = listOf(updatedButtonStateString)
                                //val success = particleDevice.callFunction("updateState", commandArgs)

                                var success = 0
                                if (updatedButtonStateString.contains("on")) {
                                    success = particleDevice.callFunction("updateStateToOn")
                                } else {
                                    success = particleDevice.callFunction("updateStateToOff")
                                }

                                if (success != 1) {
                                    throw Exception("Function 'updateState' was unsuccessful.")
                                }
                            } else {
                                Log.d("No change in state detected.. Not requesting Particle cloud state change.")
                            }

                        } finally {

                            if (oldButton.name == null || oldButton.name != updatedButton.name) {
                                // we don't want a name change failure to interrupt our state change
                                // operation .. so only do this when necessary!

                                // The 'setName' particleDevice function is purely a cloud function, so if
                                // it succeeds we can assume this new value immediately.
                                particleDevice.name = updatedButton.name!!

                                realm.executeTransaction { realm1 ->
                                    oldButton.name = updatedButton.name
                                    realm1.copyToRealmOrUpdate(oldButton)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Keep in mind this payload is limited by the Particle Cloud API to be 63 characters
    // in length...
    private fun renderPayloadFromButton(button: Button): String {

        val stateString = button.state

        return "::" + stateString + "::"
    }

    // We look for any buttons that have been in a 'pending' state for too long.
    private fun scheduleButtonTimeoutAudit() {

        // If we already have a pending audit, clear it out...
        auditHandler!!.removeCallbacks(auditRunnable)

        auditRunnable = Runnable {
            val realm = Realm.getDefaultInstance()

            realm.executeTransactionAsync { bgRealm ->
                val pendingButtons = Button.getAllButtonsInPendingState(bgRealm)

                for (pendingButton in pendingButtons) {

                    val lastStateChangeRequested = pendingButton.lastStateChangeRequested
                    val pendingDuration = DateTime.now().millis - lastStateChangeRequested!!.time
                    if (pendingDuration > PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS) {

                        Log.d("Pending button has expired.  Reverting!")
                        if (pendingButton.state == ButtonState.off_pending.name) {
                            pendingButton.state = ButtonState.on.name
                        } else if (pendingButton.state == ButtonState.on_pending.name) {
                            pendingButton.state = ButtonState.off.name
                        }

                        bgRealm.copyToRealmOrUpdate(pendingButton)

                        androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(context).sendBroadcast(Intent(USER_REQUEST_TIMEOUT))
                    }
                }
            }
            realm.close()

        }

        auditHandler!!.postDelayed(auditRunnable, PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS + 100)
    }

    companion object {

        private val Log = RoboLogger(ParticleCloudHelper::class.java)

        const val USER_REQUEST_TIMEOUT = "USER_REQUEST_TIMEOUT"

        private val PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS: Long = 15000
    }
}
