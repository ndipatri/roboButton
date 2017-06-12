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
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher;
import com.ndipatri.iot.roboButton.utils.GeoLocationHelper;
import com.ndipatri.iot.roboButton.utils.NotificationEngine;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.MotionDetector;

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
    GeoLocationHelper geoLocationHelper;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Inject
    protected NotificationEngine notificationEngine;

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
    private Disposable proximalContextChangedDisposable;
    private Disposable geoLocationEventDisposable;

    private boolean inMotion;
    private boolean nearGeoBeacons;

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

        notificationEngine.start();

        registerForNearbyBeacons();

        registerForNearbyButtons();

        motionDisposable = registerForMotionDetection();
        screenWakeDisposable = registerForScreenWakeBroadcast();
        appWatcherDisposable = registerForAppWatcherChanged();
        bluetoothStateChangeDisposable = registerForBluetoothStateChangeBroadcast();
        buttonToggleDisposable = registerForButtonToggleBroadcast();
        proximalContextChangedDisposable = registerForProximalContextChanged();
        geoLocationEventDisposable = registerForGeoLocationEvents();

        configureProvidersBasedOnSystemStateChange();
    }

    private void registerForNearbyButtons() {
        nearbyButtons = buttonDao.getAllNearbyButtons(realm);
        nearbyButtons.addChangeListener(element -> notificationEngine.updateNotifications());
    }

    private Disposable registerForGeoLocationEvents() {
        return geoLocationHelper.getGeoLocationEvents().subscribe(
                nearGeoLocatedBeacon -> {
                    if (nearGeoLocatedBeacon) {
                        Log.d("We are near a geoLocated beacon.");

                        nearGeoBeacons = true;

                        motionDetector.startMotionSensor();
                    } else {
                        Log.d("We are far from a geoLocated beacon.");
                        motionDetector.stopMotionSensor();

                        nearGeoBeacons = false;
                        inMotion = false;
                    }

                    configureProvidersBasedOnSystemStateChange();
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
                    configureProvidersBasedOnSystemStateChange();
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
            configureProvidersBasedOnSystemStateChange();
        });
    }

    private Disposable registerForAppWatcherChanged() {
        return applicationWatcher.getAppState().subscribe(app_state -> configureProvidersBasedOnSystemStateChange());
    }

    private Disposable registerForBluetoothStateChangeBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);

        return RxBroadcast.fromBroadcast(this, filter).subscribe(intent -> {
            Log.d("BluetoothStateChangeBroadcast received ...");
            configureProvidersBasedOnSystemStateChange();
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

    private Disposable registerForProximalContextChanged() {
        return RBApplication.getInstance().getProximalContextEnabled().asObservable().subscribe(proximalContextEnabled -> {
            Log.d("ProximalContextEnabled change detected (" + proximalContextEnabled + ") ...");
            configureProvidersBasedOnSystemStateChange();
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        particleCloudHelper.unsubscribeFromCloudEvents();

        realm.close();

        notificationEngine.stop();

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

        if (null != proximalContextChangedDisposable) {
            proximalContextChangedDisposable.dispose();
        }

        if (null != geoLocationEventDisposable) {
            geoLocationEventDisposable.dispose();
        }

        unregisterForNearbyButtons();
        unregisterForNearbyBeacons();
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d("onStartCommand()");

        configureProvidersBasedOnSystemStateChange();

        return START_STICKY;
    }

    protected void configureProvidersBasedOnSystemStateChange() {

        boolean shouldListenForButtonEvents = false;
        boolean shouldSearchForBeacons = false;
        boolean isScreenOn = RBApplication.getInstance().isScreenOn();
        boolean isAppForegrounded = !RBApplication.getInstance().isInBackground();
        boolean isProximalContextEnabled = RBApplication.getInstance().isProximalContextEnabled();

        if (bluetoothProvider.isBluetoothSupported() &&
            bluetoothProvider.isBluetoothEnabled() &&
                isProximalContextEnabled &&
                (isAppForegrounded ||
                 (nearGeoBeacons && (isScreenOn || inMotion)))) {

            // We want to search for beacons even if proximalContext is
            // disabled as we display nearby beacon information regardless.
            shouldSearchForBeacons = true;
        }

        if (isScreenOn || (isProximalContextEnabled && inMotion)) {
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

        notificationEngine.updateNotifications();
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

            if (RBApplication.getInstance().isProximalContextEnabled() &&
                    RBApplication.getInstance().isAutoModeEnabled() &&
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