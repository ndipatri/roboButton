package com.ndipatri.iot.roboButton.services

import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.widget.Toast
import com.cantrowitz.rxbroadcast.RxBroadcast
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider
import com.ndipatri.iot.roboButton.utils.*
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudSubscriber
import io.reactivex.CompletableObserver
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.disposables.Disposable
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import java.lang.Exception
import javax.inject.Inject

/**
 * This synthesizes various system state to determine when we should be scanning for beacons
 * and when we should be scanning for buttons.
 */
class SystemStateService : Service() {

    init {
        RBApplication.instance.graph.inject(this)
    }

    @Inject
    lateinit var motionDetector: MotionDetector

    @Inject
    lateinit var geoFenceScanner: GeoFenceScanner

    @Inject
    lateinit var bluetoothProvider: BluetoothProvider

    @Inject
    lateinit var beaconDiscoveryProvider: BeaconDiscoveryProvider

    @Inject
    lateinit var particleCloudHelper: ParticleCloudHelper

    @Inject
    lateinit var particleCloudSubscriber: ParticleCloudSubscriber

    @Inject
    lateinit var notificationGenerator: NotificationGenerator

    @Inject
    lateinit var applicationWatcher: ApplicationWatcher

    private lateinit var serviceScope: CoroutineScope

    private var realm = Realm.getDefaultInstance()

    private var compositeDispoable: CompositeDisposable = CompositeDisposable()

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private lateinit var nearbyBeacons: RealmResults<EddystoneBeacon>

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private lateinit var nearbyButtons: RealmResults<Button>

    private var inMotion: Boolean = false
    private var inRoboFence: Boolean = false

    override fun onBind(intent: Intent): IBinder? {
        return null
    }

    override fun onCreate() {
        super.onCreate()

        Log.d("onCreate()")

        serviceScope = CoroutineScope(Dispatchers.Main + Job())

        registerForNearbyBeacons()
        registerForNearbyButtons()

        compositeDispoable.addAll(
                registerForScreenWakeBroadcast(),
                registerForBluetoothStateChangeBroadcast(),
                registerForButtonToggleBroadcast())

        registerForMotionDetection()
        registerForGeoLocationEvents()
        registerForAppWatcherChanged()

        configureProvidersBasedOnSystemStateChange()
    }

    // This can be called multiple times during the lifetime of the app ...
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        Log.d("onStartCommand()")

        updateServiceState()

        return Service.START_STICKY
    }

    private fun updateServiceState() {

        configureProvidersBasedOnSystemStateChange()

        Log.d("Foregrounding service...")

        // This service is always foregrounded so we can always be running...
        generateCurrentNotification().apply {
            startForeground(notificationId, notification)
        }
    }

    private fun generateCurrentNotification(): NotificationGenerator.GeneratedNotification {
        var foregroundNotification: NotificationGenerator.GeneratedNotification? = null

        val nearbyButtons = Button.getAllNearbyButtons(realm)
        Log.d("Nearby buttons($nearbyButtons).")
        for (nearbyButton in nearbyButtons) {

            // we're close to at least one RoboButton!

            val notificationId = nearbyButton.id.hashCode()

            foregroundNotification = notificationGenerator.generateButtonStateNotification(nearbyButton, notificationId)
            Log.d("Generated notification for button ($notificationId) ...")

            break // NJD TODO - for now create single notification for buttons.. we'll figure out notification groups
            // later
        }

        if (null == foregroundNotification && beaconDiscoveryProvider.isScanning) {

            // We're scanning for beacons ...
            foregroundNotification = notificationGenerator.generateScanningNotification(R.string.scanning_for_nearby_buttons)
            Log.d("Generated notification for beacon scanning ...")
        }

        if (null == foregroundNotification) {

            // At the very least, we're monitoring geo-fenced beacons
            foregroundNotification = notificationGenerator.generateScanningNotification(R.string.scanning_for_nearby_fences)
        }

        return foregroundNotification
    }

    private fun registerForNearbyButtons() {
        nearbyButtons = Button.getAllNearbyButtons(realm).apply {
            addChangeListener { nearbyButtons ->
                Log.d("NearbyButtons list updated...($nearbyButtons).")
                updateServiceState() }
        }
    }

    private fun registerForNearbyBeacons() {
        nearbyBeacons = EddystoneBeacon.getNearbyBeacons(realm).apply {
            addChangeListener { _, changeSet ->
                Log.d("NearbyBeacons list updated...($nearbyBeacons).")

                // we only care about beacons that are no longer in range or are newly in range...
                if (changeSet!!.deletionRanges!!.isNotEmpty()|| changeSet!!.insertionRanges!!.isNotEmpty()) {
                    Log.d("Range information has changed.")

                    updateProximityStateOfAllAutoEnabledButtons()
                    configureProvidersBasedOnSystemStateChange()
                }
            }
        }
    }

    private fun unregisterForNearbyBeacons() {
        nearbyBeacons.removeAllChangeListeners()
    }

    private fun unregisterForNearbyButtons() {
        nearbyButtons.removeAllChangeListeners()
    }

    @UseExperimental(FlowPreview::class)
    private fun registerForGeoLocationEvents() {
        serviceScope.launch {
            try {
                geoFenceScanner.geoLocationEvents.collect {
                    inRoboFence = it
                    if (inRoboFence) {
                        Log.d("We are near a geoLocated beacons.")

                        motionDetector.startMotionSensor()
                    } else {
                        Log.d("We are far from a geoLocated beacons.")
                        motionDetector.stopMotionSensor()

                        inMotion = false
                    }

                    updateServiceState()
                }
            } catch (e: Throwable) {
                Log.e("Exception on approachingGeoLocatedBeacons stream.", e)
            }
        }
    }

    private fun registerForMotionDetection() {
        serviceScope.launch {

            try {
                motionDetector.inMotionEvents.collect { inMotion ->
                    Log.d("New Motion Sample (inMotionNearGeoBeacons='$inMotion')")
                    this@SystemStateService.inMotion = inMotion
                    updateServiceState()
                }
            } catch (th: Throwable) {
                Log.e("Exception on inMotionNearGeoBeacons stream.", th)
            }
        }
    }

    private fun registerForScreenWakeBroadcast(): Disposable {
        val screenStateFilter = IntentFilter()
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF)
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON)

        return RxBroadcast.fromBroadcast(this, screenStateFilter).subscribe { _ ->
            Log.d("ScreenWakeBroadcast received ...")
            updateServiceState()
        }
    }

    private fun registerForAppWatcherChanged() {
        serviceScope.launch {
            applicationWatcher.appStateChange.collect { updateServiceState() }
        }
    }

    private fun registerForBluetoothStateChangeBroadcast(): Disposable {
        val filter = IntentFilter()
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)

        return RxBroadcast.fromBroadcast(this, filter).subscribe { intent ->
            Log.d("BluetoothStateChangeBroadcast received ...")
            updateServiceState()
        }
    }

    private fun registerForButtonToggleBroadcast(): Disposable {
        val filter = IntentFilter()
        filter.addAction(BUTTON_TOGGLE_INTENT_ACTION)

        return RxBroadcast.fromBroadcast(this, filter).subscribe { intent ->
            Log.d("ButtonToggleBroadcast received ...")

            var analogValue = intent.getStringExtra("analogValue") ?: "50"

            toggleButton(intent.getStringExtra(BUTTON_ID), analogValue)
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        Log.d("onDestroy()")

        beaconDiscoveryProvider.stopBeaconDiscovery()

        serviceScope.launch {
            particleCloudSubscriber.unsubscribeToCloudEventsShared.execute()

            // Service no longer needs this scope.
            cancel()
        }

        realm.close()

        compositeDispoable.dispose()

        unregisterForNearbyButtons()
        unregisterForNearbyBeacons()
    }

    private fun configureProvidersBasedOnSystemStateChange() {

        var shouldListenForButtonEvents = false
        var shouldSearchForBeacons = false
        val isScreenOn = RBApplication.instance.isScreenOn
        val isAppForegrounded = !RBApplication.instance.isInBackground

        Log.d("isAppForegrounded: $isAppForegrounded")

        if (bluetoothProvider.isBluetoothSupported &&
            bluetoothProvider.isBluetoothEnabled &&
            (isAppForegrounded || inRoboFence && (isScreenOn || inMotion))) {

            shouldSearchForBeacons = true
        }

        if (isScreenOn || inMotion) {
            shouldListenForButtonEvents = true
        }

        serviceScope.launch {
            if (shouldListenForButtonEvents) {
                particleCloudSubscriber.subscribeToCloudEventsShared.execute()
            } else {
                particleCloudSubscriber.unsubscribeToCloudEventsShared.execute()
            }
        }

        if (shouldSearchForBeacons) {
            Log.d("Starting beacon scanning...")
            beaconDiscoveryProvider.startBeaconDiscovery()
        } else {
            Log.d("Stopping beacon scanning...")
            beaconDiscoveryProvider.stopBeaconDiscovery()
        }

        Log.d("SystemState: " +
                "isScreenOn='" + isScreenOn +
                "', isAppForegrounded='" + isAppForegrounded +
                "', inRoboFence='" + inRoboFence +
                "', inMotion='" + inMotion + "'.")
    }

    private fun toggleButton(buttonId: String, analogValue: String) {

        Log.d("Request to toggle button.")

        val existingButton = Button.getButtonById(realm, buttonId)

        if (null != existingButton) {

            // We're now using this as a simple DTO.. not a DAO..
            val detachedButton = realm.copyFromRealm(existingButton)

            if (detachedButton.isEnabled) {

                detachedButton.toggle()

                serviceScope.launch {

                    try {
                        particleCloudHelper.updateButton(detachedButton, analogValue)
                    } catch (th: Throwable) {
                        val msg = "Failed to toggle remote button state."
                        Log.e(msg, th)
                        if (!RBApplication.instance.isInBackground) {
                            Toast.makeText(this@SystemStateService, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private fun updateProximityStateOfAllAutoEnabledButtons() {

        serviceScope.launch {

            for (connectedButton in Button.getAllConnectedButtons(realm)) {

                var desiredState: String? = null

                if (connectedButton.isAutoMode &&
                        null != connectedButton.associatedBeacon &&
                        connectedButton.associatedBeacon!!.isRangeStateChanged) {

                    if (connectedButton.associatedBeacon!!.inRange) {
                        Log.d("Button is nearby... ($connectedButton).")

                        if (!connectedButton.isEnabled) {
                            // button is disabled and newly nearby
                            Log.d("AutoMode: Enabling Nearby Button '$connectedButton'...")
                            desiredState = ButtonState.off.name
                        }
                    } else {
                        Log.d("Button is remote...")

                        if (connectedButton.isEnabled) {
                            // button is enabled and newly remote
                            Log.d("AutoMode: Disabling Remote Button '$connectedButton'...")
                            desiredState = ButtonState.disabled.name
                        }
                    }
                }

                // We're now using this as a simple DTO.. not a DAO..
                val detachedButton = realm.copyFromRealm(connectedButton)

                if (null != desiredState) {

                    Log.d("Button has state change...")
                    detachedButton.state = desiredState

                    val buttonName = detachedButton.name

                    try {
                        particleCloudHelper.updateButton(detachedButton)
                    } catch (th: Throwable) {
                        if (!RBApplication.instance.isInBackground) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(RBApplication.instance.applicationContext,
                                        "Failed to 'auto-on' button '$buttonName'.",
                                        Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {

                // otherwise, below change would create positive feedback loop with Realm notification ...
                unregisterForNearbyBeacons()

                // How reset the 'rangeStateChanged' flag on all beacons.
                realm.executeTransaction { realm1 ->
                    for (beacon in EddystoneBeacon.getAllBeacons(realm)) {
                        beacon.isRangeStateChanged = false
                    }
                }

                registerForNearbyBeacons()
            }
        }
    }

    companion object {

        private val Log = RoboLogger(SystemStateService::class.java)

        val BUTTON_TOGGLE_INTENT_ACTION = "com.ndipatri.iot.roboButton.intent.action.TOGGLE"

        val BUTTON_ID = "com.ndipatri.iot.roboButton.BUTTON_ID"
    }
}