package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;
import android.widget.Toast;

import com.cantrowitz.rxbroadcast.RxBroadcast;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher;
import com.ndipatri.iot.roboButton.utils.GeoLocatedBeaconScanner;
import com.ndipatri.iot.roboButton.utils.MotionDetector;
import com.ndipatri.iot.roboButton.utils.NotificationGenerator;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Collection;

import javax.inject.Inject;

import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.OrderedCollectionChangeSet;
import io.realm.OrderedRealmCollectionChangeListener;
import io.realm.Realm;
import io.realm.RealmResults;

/**
 * This synthesizes various system state to determine when we should be scanning for beacons
 * and when we should be scanning for buttons.
 */
public class SystemStateService extends Service {

    private static RoboLogger Log = new RoboLogger(SystemStateService.class);

    public static final String BUTTON_TOGGLE_INTENT_ACTION = "com.ndipatri.iot.roboButton.intent.action.TOGGLE";

    public static final String BUTTON_ID = "com.ndipatri.iot.roboButton.BUTTON_ID";

    @Inject
    MotionDetector motionDetector;

    @Inject
    GeoLocatedBeaconScanner geoLocatedBeaconScanner;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Inject
    protected NotificationGenerator notificationGenerator;

    @Inject
    protected BeaconDao beaconDao;

    @Inject
    protected ButtonDao buttonDao;

    @Inject
    protected ApplicationWatcher applicationWatcher;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Realm realm;

    private Disposable motionDisposable;
    private Disposable screenWakeDisposable;
    private Disposable appWatcherDisposable;
    private Disposable bluetoothStateChangeDisposable;
    private Disposable buttonToggleDisposable;
    private Disposable geoLocationEventDisposable;

    private boolean inMotion;
    private boolean inRoboFence;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private RealmResults<EddystoneBeacon> nearbyBeacons;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private RealmResults<Button> nearbyButtons;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        realm = Realm.getDefaultInstance();

        registerForNearbyBeacons();

        registerForNearbyButtons();

        motionDisposable = registerForMotionDetection();
        screenWakeDisposable = registerForScreenWakeBroadcast();
        appWatcherDisposable = registerForAppWatcherChanged();
        bluetoothStateChangeDisposable = registerForBluetoothStateChangeBroadcast();
        buttonToggleDisposable = registerForButtonToggleBroadcast();
        geoLocationEventDisposable = registerForGeoLocationEvents();

        configureProvidersBasedOnSystemStateChange();
    }

    // Recall that this can be called multiple times during the lifetime of the app ...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d("onStartCommand()");

        updateServiceState();

        return START_STICKY;
    }

    private void updateServiceState() {

        // NJD TODO experiment to see how geoLocationHelper is staying connected or not...
        geoLocatedBeaconScanner.reconnect();

        NotificationGenerator.GeneratedNotification foregroundNotification = null;

        configureProvidersBasedOnSystemStateChange();

        Collection<Button> nearbyButtons = buttonDao.getAllNearbyButtons(realm);
        Log.d("Nearby buttons(" + nearbyButtons + ").");
        for (Button nearbyButton : nearbyButtons) {

            // we're close to at least one RoboButton!

            int notificationId = nearbyButton.getId().hashCode();

            foregroundNotification = notificationGenerator.generateButtonStateNotification(nearbyButton, notificationId);
            Log.d("Generated notification for button (" + notificationId + ") ...");

            break; // NJD TODO - for now create single notification for buttons.. we'll figure out notification groups
            // later
        }

        if (null == foregroundNotification && beaconDiscoveryProvider.isScanning()) {

            // We're scanning for beacons ...
            foregroundNotification = notificationGenerator.generateBeaconScanningNotification();
            Log.d("Generated notification for beacon scanning ...");
        }

        if (null == foregroundNotification) {

            // At the very least, we're monitoring geo-fenced beacons
            foregroundNotification = notificationGenerator.generateGeoFencingNotification();
        }

        if (null != foregroundNotification) {
            Log.d("Pending notification.  Foregrounding service.");

            startForeground(foregroundNotification.notificationId, foregroundNotification.notification);
        } else {
            Log.d("No Pending notifications. Not promoting service to foreground.");
        }
    }

    private void registerForNearbyButtons() {
        nearbyButtons = buttonDao.getAllNearbyButtons(realm);
        nearbyButtons.addChangeListener(element -> updateServiceState());
    }

    private Disposable registerForGeoLocationEvents() {
        return geoLocatedBeaconScanner.getGeoLocationEvents().subscribe(
                nearGeoLocatedBeacon -> {
                    if (nearGeoLocatedBeacon) {
                        Log.d("We are near a geoLocated beacons.");

                        inRoboFence = true;

                        motionDetector.startMotionSensor();
                    } else {
                        Log.d("We are far from a geoLocated beacons.");
                        motionDetector.stopMotionSensor();

                        inRoboFence = false;
                        inMotion = false;
                    }

                    updateServiceState();
                },

                throwable -> {
                    Log.e("Exception on approachingGeoLocatedBeacons stream.", throwable);
                });
    }

    private Disposable registerForMotionDetection() {
        return motionDetector.getInMotionEvents().subscribe(
                inMotion -> {
                    Log.d("New Motion Sample (inMotionNearGeoBeacons='" + inMotion + "')");
                    SystemStateService.this.inMotion = inMotion;
                    updateServiceState();
                },

                throwable -> {
                    Log.e("Exception on inMotionNearGeoBeacons stream.", throwable);
                });
    }

    private Disposable registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);

        return RxBroadcast.fromBroadcast(this, screenStateFilter).subscribe(intent -> {
            Log.d("ScreenWakeBroadcast received ...");
            updateServiceState();
        });
    }

    private Disposable registerForAppWatcherChanged() {
        return applicationWatcher.getAppState().subscribe(app_state -> updateServiceState());
    }

    private Disposable registerForBluetoothStateChangeBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);

        return RxBroadcast.fromBroadcast(this, filter).subscribe(intent -> {
            Log.d("BluetoothStateChangeBroadcast received ...");
            updateServiceState();
        });
    }

    private Disposable registerForButtonToggleBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BUTTON_TOGGLE_INTENT_ACTION);

        return RxBroadcast.fromBroadcast(this, filter).subscribe(intent -> {
            Log.d("ButtonToggleBroadcast received ...");
            toggleButton(intent.getStringExtra(BUTTON_ID));
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        particleCloudHelper.unsubscribeFromCloudEvents();

        realm.close();

        if (null != motionDisposable) {
            motionDisposable.dispose();
        }

        if (null != screenWakeDisposable) {
            screenWakeDisposable.dispose();
        }

        if (null != appWatcherDisposable) {
            appWatcherDisposable.dispose();
        }

        if (null != bluetoothStateChangeDisposable) {
            bluetoothStateChangeDisposable.dispose();
        }

        if (null != buttonToggleDisposable) {
            buttonToggleDisposable.dispose();
        }

        if (null != geoLocationEventDisposable) {
            geoLocationEventDisposable.dispose();
        }

        unregisterForNearbyButtons();
        unregisterForNearbyBeacons();
    }

    protected void configureProvidersBasedOnSystemStateChange() {

        boolean shouldListenForButtonEvents = false;
        boolean shouldSearchForBeacons = false;
        boolean isScreenOn = RBApplication.getInstance().isScreenOn();
        boolean isAppForegrounded = !RBApplication.getInstance().isInBackground();

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled() &&
                (isAppForegrounded ||
                        (inRoboFence && (isScreenOn || inMotion)))) {

            shouldSearchForBeacons = true;
        }

        if (isScreenOn || inMotion) {
            shouldListenForButtonEvents = true;
        }

        if (shouldListenForButtonEvents) {
            particleCloudHelper.subscribeToCloudEvents();
        } else {
            particleCloudHelper.unsubscribeFromCloudEvents();
        }

        if (shouldSearchForBeacons) {
            Log.d("Starting beacon scanning...");
            beaconDiscoveryProvider.startBeaconDiscovery();
        } else {
            Log.d("Stopping beacon scanning...");
            beaconDiscoveryProvider.stopBeaconDiscovery();
        }

        Log.d("SystemState: " +
            "isScreenOn='" + isScreenOn +
            "', isAppForegrounded='" + isAppForegrounded +
            "', inRoboFence='" + inRoboFence +
            "', inMotion='" + inMotion + "'.");
    }

    public void toggleButton(String buttonId) {

        Log.d("Request to toggle button.");

        Button existingButton = buttonDao.getButtonById(realm, buttonId);

        if (null != existingButton) {

            // We're now using this as a simple DTO.. not a DAO..
            Button detachedButton = realm.copyFromRealm(existingButton);

            if (detachedButton.isEnabled()) {

                detachedButton.toggle();

                particleCloudHelper.updateButton(detachedButton).subscribe(new CompletableObserver() {
                    @Override
                    public void onSubscribe(Disposable d) {

                    }

                    @Override
                    public void onComplete() {

                    }

                    @Override
                    public void onError(Throwable throwable) {
                        String msg = "Failed to toggle remote button state.";
                        Log.e(msg, throwable);
                        if (!RBApplication.getInstance().isInBackground()) {
                            Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }
    }

    private RealmResults<EddystoneBeacon> registerForNearbyBeacons() {
        nearbyBeacons = beaconDao.getNearbyBeacons(realm);
        nearbyBeacons.addChangeListener(new OrderedRealmCollectionChangeListener<RealmResults<EddystoneBeacon>>() {
            @Override
            public void onChange(RealmResults<EddystoneBeacon> collection, OrderedCollectionChangeSet changeSet) {
                Log.d("NearbyBeacons list updated...(" + nearbyBeacons + ").");

                // we only care about beacons that are no longer in range or are newly in range...
                if (changeSet.getDeletionRanges().length > 0 || changeSet.getInsertionRanges().length > 0) {
                    Log.d("Range informatino has changed.");

                    updateProximityStateOfAllAutoEnabledButtons();
                    configureProvidersBasedOnSystemStateChange();
                }
            }
        });

        return nearbyBeacons;
    }

    private void unregisterForNearbyBeacons() {
        if (null != nearbyBeacons) {
            nearbyBeacons.removeAllChangeListeners();
        }
    }

    private void unregisterForNearbyButtons() {
        if (null != nearbyButtons) {
            nearbyButtons.removeAllChangeListeners();
        }
    }

    private void updateProximityStateOfAllAutoEnabledButtons() {

        for (Button connectedButton : buttonDao.getAllConnectedButtons(realm)) {

            String desiredState = null;

            if (RBApplication.getInstance().isAutoModeEnabled() &&
                    connectedButton.isAutoMode() &&
                    null != connectedButton.getAssociatedBeacon() &&
                    connectedButton.getAssociatedBeacon().isRangeStateChanged()) {

                if (connectedButton.getAssociatedBeacon().isInRange()) {
                    Log.d("Button is nearby... (" + connectedButton + ").");

                    if (!connectedButton.isEnabled()) {
                        // button is disabled and newly nearby
                        Log.d("AutoMode: Enabling Nearby Button '" + connectedButton + "'...");
                        desiredState = ButtonState.off.name();
                    }
                } else {
                    Log.d("Button is remote...");

                    if (connectedButton.isEnabled()) {
                        // button is enabled and newly remote
                        Log.d("AutoMode: Disabling Remote Button '" + connectedButton + "'...");
                        desiredState = ButtonState.disabled.name();
                    }
                }
            }

            // We're now using this as a simple DTO.. not a DAO..
            Button detachedButton = realm.copyFromRealm(connectedButton);

            if (null != desiredState) {

                Log.d("Button has state change...");
                detachedButton.setState(desiredState);

                final String buttonName = detachedButton.getName();

                particleCloudHelper.updateButton(detachedButton).subscribe(
                        new CompletableObserver() {
                            @Override
                            public void onSubscribe(Disposable d) {

                            }

                            @Override
                            public void onComplete() {

                            }

                            @Override
                            public void onError(Throwable e) {
                                if (!RBApplication.getInstance().isInBackground()) {
                                    Toast.makeText(RBApplication.getInstance().getApplicationContext(),
                                            "Failed to 'auto-on' button '" + buttonName + "'.",
                                            Toast.LENGTH_SHORT).show();
                                }

                            }
                        }
                );
            }
        }


        // otherwise, below change would create positive feedback loop with Realm notification ...
        unregisterForNearbyBeacons();

        // How reset the 'rangeStateChanged' flag on all beacons.
        realm.executeTransaction(realm1 -> {
            for (EddystoneBeacon beacon : beaconDao.getAllBeacons(realm)) {
                beacon.setRangeStateChanged(false);
            }
        });

        registerForNearbyBeacons();
    }
}