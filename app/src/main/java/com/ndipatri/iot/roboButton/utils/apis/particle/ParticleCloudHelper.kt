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
import io.particle.android.sdk.cloud.exceptions.ParticleCloudException
import io.reactivex.*
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import io.realm.Realm
import org.joda.time.DateTime
import java.io.IOException

class ParticleCloudHelper(private val context: Context) {

    private var cloudSubscription: Long? = null

    private var auditHandler: Handler? = null
    private var auditRunnable: Runnable? = null

    private val initParticleCloud = Completable.create { subscriber ->

        try {
            ParticleCloudSDK.init(context)
            // This gets converted to a token w/ refresh support so it does not expire.
            ParticleCloudSDK.getCloud().logIn(context.resources.getString(R.string.particlePhotonLogin), context.resources.getString(R.string.particlePhotonPassword))
            Log.d("Successfully logged into Particle cloud.")
        } catch (e: ParticleCloudException) {
            Log.e("Exception while initializing Particle cloud.", e)
            subscriber.onError(e)
        }

        subscriber.onComplete()
    }
    .cache()
    .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())

    private val buttonsFromCloud: Observable<Button>
        get() = initParticleCloud()
                .andThen(devices)
                .flatMap { particleDevice -> particleDevice.toButton().toObservable() }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())

    private val devices: Observable<ParticleDevice>
        get() = Observable.create { subscriber: ObservableEmitter<ParticleDevice> ->

            val deviceList: List<ParticleDevice>
            try {
                deviceList = ParticleCloudSDK.getCloud().devices

                for (device in deviceList) {
                    subscriber.onNext(device)
                }
            } catch (e: ParticleCloudException) {
                subscriber.onError(e)
            }

            subscriber.onComplete()
        }

                .subscribeOn(Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())


    init {
        auditHandler = Handler(Looper.getMainLooper())
    }

    private fun initParticleCloud(): Completable {
        return initParticleCloud
    }

    // Idempotent
    fun subscribeToCloudEvents() {

        if (null == cloudSubscription) {

            getSubscriptionToCloudEvents(object : ParticleEventHandler {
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
                        refreshLocalCacheWithFromCloudEvent(cloudEventType, particleEvent).subscribe(

                                { Log.d("Local button information updated from cloud event.") }

                        ) { throwable -> Log.e("Failed to retrieve STOW button information from cloud event.", throwable) }
                    }
                }

                override fun onEventError(e: Exception) {
                    Log.e("onError()", e)
                }
            })

                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())

                    .subscribe(

                            { cloudSubscription ->
                                this.cloudSubscription = cloudSubscription
                                Log.d("Successfully registered for Particle Cloud events ('$cloudSubscription').")

                                Log.d("Retrieving 'state-of-the-world'.")
                                refreshLocalCacheWithFromCloudEvent(CloudEventType.rbSOTW, null).subscribe(

                                        { Log.d("STOW button information updated from cloud event.") }

                                ) { throwable -> Log.e("Failed to retrieve STOW button information from cloud event.", throwable) }
                            }

                    ) { throwable -> Log.d("Unsuccessfully registered for Particle Cloud events ($cloudSubscription').") }
        }
    }

    // Idempotent
    fun unsubscribeFromCloudEvents() {

        if (null != cloudSubscription) {

            initParticleCloud().andThen(

                    Completable.create { subscriber ->

                        if (cloudSubscription == null) {
                            Log.d("Already unsubscribed from Particle Cloud.")
                        } else {

                            try {
                                ParticleCloudSDK.getCloud().unsubscribeFromEventWithID(cloudSubscription!!.toLong())
                            } catch (e: ParticleCloudException) {
                                subscriber.onError(e)
                            }

                            cloudSubscription = null
                        }

                        subscriber.onComplete()
                    }

                            .subscribeOn(Schedulers.io())
                            .observeOn(AndroidSchedulers.mainThread())
            )

                    .subscribe(
                            { Log.d("Successfully unsubscribed from Particle Cloud.") }

                    ) { throwable -> Log.d("Unsuccessfully unsubscribed from Particle Cloud.") }
        }
    }

    // Please be sure the passed Button is a DTO (detached) not DAO (attached to Realm)
    fun updateButton(updatedButton: Button): Completable {
        return getDevice(updatedButton.id)
                .flatMapCompletable { particleDevice ->

                    Log.d("Updating particle device: '$particleDevice'...")

                    Completable.create { subscriber ->

                        val realm = Realm.getDefaultInstance()
                        try {

                            val oldButton = Button.getButtonById(realm, updatedButton.id!!)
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
                                            subscriber.onError(Exception("Function 'updateState' was unsuccessful."))
                                        }
                                    } else {
                                        Log.d("No change in state detected.. Not requesting Particle cloud state change.")
                                    }
                                } catch (e: ParticleCloudException) {
                                    subscriber.onError(e)
                                } catch (e: IOException) {
                                    subscriber.onError(e)
                                } catch (e: ParticleDevice.FunctionDoesNotExistException) {
                                    subscriber.onError(e)
                                }

                                if (oldButton.name == null || oldButton.name != updatedButton.name) {
                                    // we don't want a name change failure to interrupt our state change
                                    // operation .. so only do this when necessary!

                                    try {
                                        // The 'setName' particleDevice function is purely a cloud function, so if
                                        // it succeeds we can assume this new value immediately.
                                        particleDevice.name = updatedButton.name!!

                                        realm.executeTransaction { realm1 ->
                                            oldButton.name = updatedButton.name
                                            realm1.copyToRealmOrUpdate(oldButton)
                                        }
                                    } catch (e: ParticleCloudException) {
                                        subscriber.onError(e)
                                    }

                                }
                            }

                        } finally {
                            realm.close()
                        }

                        subscriber.onComplete()
                    }

                            .subscribeOn(Schedulers.io())
                            .observeOn(AndroidSchedulers.mainThread())
                }
    }

    fun ParticleDevice.toButton(): Single<Button> {

        return Single.create { subscriber: SingleEmitter<Button> ->

            var deviceName = "unknown"
            try {
                deviceName = name
                Log.d("Rendering button for '$deviceName'.")

                val renderedButton = Button(id, deviceName)

                if (isConnected) {
                    Log.d("Available variables for $name is '$variables'.")
                    if (variables.keys.contains("state")) {
                        val compositeState = getStringVariable("state")
                        Log.d("Composite state for '$deviceName'is '$compositeState'. ")
                        updateButtonWithCompositeState(renderedButton, compositeState)
                    } else {
                        Log.d("Skipping button '$deviceName'. Not a valid RoboButton.")
                    }
                }

                Log.d("Button rendered.")
                subscriber.onSuccess(renderedButton)

            } catch (e: Exception) {
                Log.e("Error while rendering button '$deviceName.  Ignoring.")
            }
        }

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread())
    }

    private fun refreshLocalCacheWithFromCloudEvent(cloudEventType: CloudEventType, particleEvent: ParticleEvent?): Completable {

        // By default, we might communicate back to the cloud to retrieve ALL buttons
        // and refresh our local cache...
        var refreshCompletable = refreshStateOfTheWorld()

        // but first, we see if this default action should be superceded...

        if (cloudEventType == CloudEventType.rbState) {

            // Our cloud event is specific enough that we can simply createOrUpdate our local cache
            // directly.
            val realm = Realm.getDefaultInstance()
            val existingButton = Button.getButtonById(realm, particleEvent!!.deviceId)
            realm.close()

            if (null != existingButton) {
                refreshCompletable = Completable.create { subscriber ->

                    val thisRealm = Realm.getDefaultInstance()
                    val updatedButton = Button.getButtonById(thisRealm, particleEvent.deviceId)

                    thisRealm.executeTransaction { realm1 ->
                        updateButtonWithCompositeState(updatedButton, particleEvent.dataPayload)
                        realm1.copyToRealmOrUpdate(updatedButton!!)
                    }

                    Log.d("Local button updated with new state '" + updatedButton!!.state + "'.")

                    thisRealm.close()

                    subscriber.onComplete()

                    // NJD TODO - not the right place for this.. just wnated to see it work.
                    // too 'deep'... ParticleCloudHelper shouldn't have knwledge of this Slice...
                    Log.d("Notifying SliceProvider change just in case ...")
                    context.contentResolver.notifyChange(RoboSliceProvider.ALL_BUTTONS_URI, null)
                }
            } else {
                Log.d("Received createOrUpdate for unknown button.  Refreshing state of the world...")
                refreshCompletable = refreshStateOfTheWorld()
            }
        }

        // Now actually subscribe to the type of refresh we've chosen...
        return refreshCompletable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
    }

    private fun refreshStateOfTheWorld(): Completable {

        return buttonsFromCloud
                .flatMapCompletable { renderedButton ->
                    Completable.create { subscriber ->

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

                        subscriber.onComplete()
                    }

                            .subscribeOn(Schedulers.io())
                            .observeOn(AndroidSchedulers.mainThread())
                }
    }

    private fun getSubscriptionToCloudEvents(handler: ParticleEventHandler): Single<Long> {
        return initParticleCloud()
                .andThen(
                        Single.create { subscriber: SingleEmitter<Long> ->
                            var subscriptionId: Long? = null
                            try {
                                subscriptionId = ParticleCloudSDK.getCloud().subscribeToMyDevicesEvents(null, handler)
                            } catch (e: IOException) {
                                subscriber.onError(e)
                            }

                            subscriber.onSuccess(subscriptionId!!)
                        }

                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                )
    }

    private fun getDevice(deviceId: String?): Single<ParticleDevice> {
        return initParticleCloud()
                .andThen(
                        Single.create(SingleOnSubscribe<ParticleDevice> { subscriber ->
                            var device: ParticleDevice? = null
                            try {
                                device = ParticleCloudSDK.getCloud().getDevice(deviceId!!)
                            } catch (e: ParticleCloudException) {
                                subscriber.onError(e)
                            }

                            subscriber.onSuccess(device!!)
                        })
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                )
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

    // Keep in mind this payload is limited by the Particle Cloud API to be 63 characters
    // in length...
    private fun renderPayloadFromButton(button: Button): String {

        val stateString = button.state

        return "::" + stateString + "::"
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
