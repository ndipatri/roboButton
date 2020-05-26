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
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.utils.SharedResultSuspendFunction
import io.particle.android.sdk.cloud.ParticleCloudSDK
import io.particle.android.sdk.cloud.ParticleDevice
import io.realm.Realm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.withContext
import org.joda.time.DateTime

class ParticleCloudHelper(private val context: Context) {

    private var auditHandler: Handler? = null
    private var auditRunnable: Runnable? = null

    init {
        auditHandler = Handler(Looper.getMainLooper())
        ParticleCloudSDK.init(context)
    }

    val initParticleCloudShared = SharedResultSuspendFunction {
        withContext(Dispatchers.IO) {
            if (!ParticleCloudSDK.getCloud().isLoggedIn) {
                // This gets converted to a token w/ refresh support so it does not expire.
                Log.d("Logging in to Particle Cloud.")
                ParticleCloudSDK.getCloud().logIn(context.resources.getString(R.string.particlePhotonLogin), context.resources.getString(R.string.particlePhotonPassword))
                Log.d("Logged in to Particle Cloud.")
            }
        }
    }

    // Please be sure the passed Button is a DTO (detached) not DAO (attached to Realm)
    suspend fun updateButton(updatedButton: Button) {

        withContext(Dispatchers.IO) {

            initParticleCloudShared.execute()

            ParticleCloudSDK.getCloud().getDevice(updatedButton.id)?.let { particleDevice ->

                Log.d("Updating particle device: '$particleDevice'...")

                Realm.getDefaultInstance().let { realm ->
                    val oldButton = Button.getButtonById(realm, updatedButton.id)

                    if (null != oldButton) {

                        try {
                            // We persist all changes locally - optimistic approach
                            persistChangesLocally(realm, updatedButton, oldButton)

                            if (oldButton.remoteDataDifferentThan(updatedButton)) {

                                // For some remote changes, we can confirm they have been successful
                                // and possibly revert local changes if the remote changes fail.
                                scheduleRemoteAuditIfNecessary(updatedButton)

                                sendStateChangesToParticle(updatedButton, particleDevice)
                                sendConfigChangesToParticle(updatedButton, particleDevice)
                            } else {
                                Log.d("No remote changes necessary.. Not requesting Particle cloud changes.")
                            }

                        } finally {

                            if (oldButton.name == null || oldButton.name != updatedButton.name) {
                                // we don't want a name change failure to interrupt our remote change
                                // operation .. so only do this when necessary!

                                // The 'setName' particleDevice function is purely a cloud function, so if
                                // it succeeds we can assume this new value immediately.
                                // the following actually results in a Particle Cloud API call.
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

    private fun sendStateChangesToParticle(updatedButton: Button, particleDevice: ParticleDevice) {

        var commandArgs = ArrayList(listOf(updatedButton.renderStateChangePayload()))
        val success = particleDevice.callFunction("updateState", commandArgs)

        if (success != 1) {
            throw Exception("Function 'updateState' was unsuccessful.")
        }
    }

    private fun sendConfigChangesToParticle(updatedButton: Button, particleDevice: ParticleDevice) {
        updatedButton.renderConfigChangePayload()?.let {
            val commandArgs = ArrayList(listOf(it))
            val success = particleDevice.callFunction("updateConfig", commandArgs)

            if (success != 1) {
                throw Exception("Function 'updateConfig' was unsuccessful.")
            }
        }
    }

    // Until a change is verified by an incoming event from Particle, our proposed state change
    // is indicated as on_pending or off_pending.  This is what is stored locally.
    //
    // We don't do this for config changes at this time.  If those fail, the current screen
    // wil be wrong compared to remote value.. That's acceptable.
    private fun scheduleRemoteAuditIfNecessary(updatedButton: Button) {
        // We need to transform these before sending to Particle Cloud...
        // If the change actually succeeds, we'll get a notification and update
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

        // Since we're changing state, we want to schedule a timeout which
        // will revert our local 'pending' state if the remote change
        // doesnt happen.
        if (pendingState) {
            scheduleButtonTimeoutAudit()
        }
    }

    // We do this here because Button should not care at all about persistence layer
    private fun Button.remoteDataDifferentThan(updated: Button): Boolean {
        return updated.config != config ||
                updated.state != state
    }

    // Keep in mind this payload is limited by the Particle Cloud API to be 63 characters
    // in length...
    private fun Button.renderStateChangePayload(): String {
        return "::" + state + "::"
    }

    private fun Button.renderConfigChangePayload(): String? {
        return if (config.isEmpty()) {
            null
        } else {
            config.fold("::") { payload, currentConfig ->
                    payload.plus(currentConfig.name.plus("::${currentConfig.value}::"))
                  }
        }
    }

    private fun persistChangesLocally(realm: Realm, updatedButton: Button, oldButton: Button) {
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

            oldButton.config.clear()
            oldButton.config.addAll(updatedButton.config)

            // We store state locally and display this until we get an
            // acknowledgement via Particle event.
            realm1.copyToRealmOrUpdate(oldButton)
        }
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
