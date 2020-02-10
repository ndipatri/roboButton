package com.ndipatri.iot.roboButton.utils.apis.particle

//import io.particle.android.sdk.cloud.exceptions.ParticleCloudException
import android.content.Context
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.slices.RoboSliceProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.particle.android.sdk.cloud.ParticleCloudSDK
import io.particle.android.sdk.cloud.ParticleDevice
import io.particle.android.sdk.cloud.ParticleEvent
import io.particle.android.sdk.cloud.ParticleEventHandler
import io.realm.Realm
import kotlinx.coroutines.*

class ParticleCloudSubscriber(private val context: Context, private val particleCloudHelper: ParticleCloudHelper) {

    private var cloudSubscription: Long? = null

    // Idempotent
    suspend fun subscribeToCloudEvents() {

        if (null == cloudSubscription) {

            withContext(Dispatchers.IO) {
                try {
                    particleCloudHelper.initParticleCloudAsync(this).await()

                    cloudSubscription = ParticleCloudSDK.getCloud()
                            .subscribeToMyDevicesEvents(null, getParticleEventHandler())

                    Log.d("Successfully registered for Particle Cloud events ('$cloudSubscription').")

                    Log.d("Retrieving 'state-of-the-world'.")
                    refreshLocalCacheWithFromCloudEvent(CloudEventType.rbSOTW, null)

                    Log.d("STOW button information updated from cloud event.")
                } catch (th: Throwable) {
                    Log.e("Failed to register for Particle Cloud events.", th)
                }
            }
        }
    }

    // idempotent
    suspend fun unsubscribeFromCloudEvents() {

        if (cloudSubscription == null) {
            Log.d("already unsubscribed from particle cloud.")
        } else {
            withContext(Dispatchers.IO) {
                try {
                    particleCloudHelper.initParticleCloudAsync(this).await()

                    ParticleCloudSDK.getCloud().unsubscribeFromEventWithID(cloudSubscription!!)
                    cloudSubscription = null
                    Log.d("successfully unsubscribed from particle cloud.")
                } catch (th: Throwable) {
                    Log.d("unsuccessfully unsubscribed from particle cloud.")
                }
            }
        }
    }

    private fun getParticleEventHandler() =
            object : ParticleEventHandler {
                override fun onEvent(eventName: String, particleEvent: ParticleEvent) {
                    var eventName = eventName
                    var particleEvent = particleEvent

                    val dataPayload = particleEvent.dataPayload
                    Log.d(String.format("New Event: Raw payload is '%s'.", dataPayload))

                    // NJD TODO - This is a hack as we need to embed the 'eventName'
                    // in the payload.. 'eventName' is always coming back as 'message'...
                    if (null != dataPayload) {
                        val firstDelimIndex = dataPayload.indexOf("::")
                        if (firstDelimIndex > 0) {
                            eventName = dataPayload.substring(0, firstDelimIndex)
                            val adjustedDataPayload = dataPayload.substring(firstDelimIndex)

                            particleEvent = ParticleEvent(particleEvent.deviceId,
                                    adjustedDataPayload,
                                    particleEvent.publishedAt,
                                    particleEvent.timeToLive)
                        }
                    }

                    Log.d(String.format("New Event: '%s' with data '%s'.", eventName, dataPayload))

                    val cloudEventType = CloudEventType.fromString(eventName)

                    if (cloudEventType != CloudEventType.rbLog) {
                        try {
                            GlobalScope.launch {
                                refreshLocalCacheWithFromCloudEvent(cloudEventType, particleEvent)
                                Log.d("Local button information updated from cloud event.")
                            }
                        } catch (th: Throwable) {
                            Log.e("Failed to retrieve STOW button information from cloud event.", th)
                        }
                    }
                }

                override fun onEventError(e: Exception) {
                    Log.e("onError()", e)
                }
            }

    private suspend fun refreshLocalCacheWithFromCloudEvent(cloudEventType: CloudEventType, particleEvent: ParticleEvent?) {

        if (cloudEventType != CloudEventType.rbState) {

            // By default, we communicate back to the cloud to retrieve ALL buttons
            // and refresh our local cache...
            refreshStateOfTheWorld()

        } else {

            // Our cloud event is specific enough that we can simply createOrUpdate our local cache
            // directly.
            val realm = Realm.getDefaultInstance()
            val existingButton = Button.getButtonById(realm, particleEvent!!.deviceId)
            realm.close()

            if (null != existingButton) {

                val thisRealm = Realm.getDefaultInstance()
                val updatedButton = Button.getButtonById(thisRealm, particleEvent.deviceId)

                thisRealm.executeTransaction { realm1 ->
                    updateButtonWithCompositeState(updatedButton, particleEvent.dataPayload)
                    realm1.copyToRealmOrUpdate(updatedButton!!)
                }

                Log.d("Local button updated with new state '" + updatedButton!!.state + "'.")

                thisRealm.close()

                // NJD TODO - not the right place for this.. just wnated to see it work.
                // too 'deep'... ParticleCloudHelper shouldn't have knwledge of this Slice...
                Log.d("Notifying SliceProvider change just in case ...")
                context.contentResolver.notifyChange(RoboSliceProvider.ALL_BUTTONS_URI, null)
            }
        }
    }

    private suspend fun refreshStateOfTheWorld() {

        coroutineScope {
            particleCloudHelper.initParticleCloudAsync(this).await()

            ParticleCloudSDK.getCloud().devices
                    .filter { particleDevice ->
                        particleDevice.id != null && particleDevice.name != null
                    }
                    .map { particleDevice ->
                        particleDevice.toButton()
                    }
                    .map { renderedButton ->
                        Log.d("Rendered Button: '$renderedButton'.")

                        val realm = Realm.getDefaultInstance()

                        // We need to copy over all locally persisted information onto new set
                        // of buttons from cloud..
                        // These cloud buttons are un-attached to Realm...
                        val localButton = Button.getButtonById(realm, renderedButton.id!!)
                        if (null != localButton) {
                            renderedButton.associatedBeacon = localButton.associatedBeacon
                            renderedButton.isAutoMode = localButton.isAutoMode
                        }

                        realm.executeTransaction { realm1 -> realm1.copyToRealmOrUpdate(renderedButton) }

                        realm.close()
                    }
        }
    }

    private suspend fun getButtonsFromCloudAsync(scope: CoroutineScope): Deferred<List<Button>> {

        return scope.async(Dispatchers.IO) {
            particleCloudHelper.initParticleCloudAsync(this).await()

            ParticleCloudSDK.getCloud().devices
                    .filter { particleDevice ->
                        particleDevice.id != null && particleDevice.name != null
                    }
                    .map { particleDevice ->
                        particleDevice.toButton()
                    }
        }
    }

    private fun ParticleDevice.toButton(): Button {

        val renderedButton = Button(id, name)

        Log.d("Rendering button for '$name'.")

        if (isConnected) {
            Log.d("Available variables for $name is '$variables'.")
            if (variables.keys.contains("state")) {
                val compositeState = getStringVariable("state")
                Log.d("Composite state for '$name'is '$compositeState'. ")
                updateButtonWithCompositeState(renderedButton, compositeState)
            } else {
                Log.d("Skipping button '$name'. Not a valid RoboButton.")
            }
        }

        Log.d("Button rendered.")

        return renderedButton
    }

    // Composite state looks like:
    // :: <state> ::
    private fun updateButtonWithCompositeState(button: Button?, compositeState: String) {

        // NJD TODO - eventually we might bring other comopsite data in (e.g. state2? or
        // analog range values for servos
        val payloadArray = compositeState.split("::".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()

        Log.d("Updating Button with Payload: $compositeState.")

        button!!.state = payloadArray[1]
    }

    enum class CloudEventType {
        rbSOTW,
        rbState,
        rbLog;


        companion object {

            fun fromString(eventName: String): CloudEventType {
                for (cloudEvent in values()) {
                    if (eventName == cloudEvent.name) {
                        return cloudEvent
                    }
                }

                return rbSOTW
            }
        }
    }

    companion object {
        private val Log = RoboLogger(ParticleCloudSubscriber::class.java)
    }
}
