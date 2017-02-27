package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.widget.Toast;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.StopAllButtonCommunicationsEvent;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationEngine;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;
import com.squareup.otto.Subscribe;

import java.util.Collection;

import javax.inject.Inject;

import io.reactivex.CompletableObserver;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

/**
 * This synthesizes various system state to determine when we should be scanning for beacons
 * and when we should be scanning for buttons.
 */
public class SystemStateService extends Service {

    private static RoboLogger Log = new RoboLogger(SystemStateService.class);

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    @Inject
    BeaconDao beaconDao;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Inject
    protected NotificationEngine notificationEngine;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Realm realm;

    private Disposable stillnessDisposable;

    private boolean inMotion;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        realm = Realm.getDefaultInstance();

        bus.register(this);

        notificationEngine.start();

        registerForScreenWakeBroadcast();
        registerForBluetoothBroadcast();
        stillnessDisposable = registerForStillnessDetection();
    }

    private Disposable registerForStillnessDetection() {
        return stillnessDetector.getInMotionEvents().subscribe(
                inMotion -> {
                    Log.d("New Stillness Sample (" + inMotion + "')");
                    SystemStateService.this.inMotion = inMotion;
                    configureProvidersBasedOnSystemStateChange();
                },

                throwable -> {
                    Log.e("Exception on inMotion steam.", throwable);
                });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        particleCloudHelper.unsubscribeFromCloudEvents();

        bus.post(new StopAllButtonCommunicationsEvent());

        realm.close();
        bus.unregister(this);

        notificationEngine.stop();

        unregisterForScreenWakeBroadcast();
        unregisterForBluetoothBroadcast();

        if (null != stillnessDisposable) {
            stillnessDisposable.dispose();
        }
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

        if (bluetoothProvider.isBluetoothSupported() &&
            bluetoothProvider.isBluetoothEnabled() &&
            (isScreenOn || inMotion)) {

            // We want to search for beacons even if proximalContext is
            // disabled as we display nearby beacon information regardless.
            shouldSearchForBeacons = true;
        }

        if (isScreenOn || (RBApplication.getInstance().isProximalContextEnabled() && inMotion))
        {
            // If proximity is on, we need to have updated button state information even when in background
            // so the 'auto' feature works properly.
            shouldListenForButtonEvents = true;
        }

        if (shouldListenForButtonEvents) {
            particleCloudHelper.subscribeToCloudEvents();
        } else {
            particleCloudHelper.unsubscribeFromCloudEvents();
        }

        if (shouldSearchForBeacons) {
            beaconDiscoveryProvider.startBeaconDiscovery();
        } else {
            beaconDiscoveryProvider.stopBeaconDiscovery();
        }
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        this.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    private void registerForBluetoothBroadcast() {
        IntentFilter filter1 = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        this.registerReceiver(bluetoothReceiver, filter1);
    }

    private void unregisterForScreenWakeBroadcast() {
        this.unregisterReceiver(screenWakeReceiver);
    }

    private void unregisterForBluetoothBroadcast() {
        this.unregisterReceiver(bluetoothReceiver);
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            bus.post(new UserActivityEvent());
        }
    };

    private final BroadcastReceiver bluetoothReceiver = new BroadcastReceiver() {

        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = intent.getAction();

            if (action.equals(BluetoothAdapter.ACTION_STATE_CHANGED)) {
                final int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                switch(state) {

                    case BluetoothAdapter.STATE_OFF:
                        break;

                    case BluetoothAdapter.STATE_TURNING_OFF:
                        Log.d("bluetooth adapter turned off.. restarting");
                        new Handler().postDelayed(() -> {
                            BluetoothAdapter.getDefaultAdapter().enable();
                        }, 500);
                        break;

                    case BluetoothAdapter.STATE_ON:
                        break;

                    case BluetoothAdapter.STATE_TURNING_ON:
                        break;
                }
            }
        }
    };

    @Subscribe
    public void onUserActivityEvent(UserActivityEvent userActivityEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBluetoothStateChange(BluetoothStateChangeEvent event) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onToggleButtonStateRequest(ToggleButtonStateRequest toggleButtonStateRequest) {

        Log.d("Request to toggle button.");

        Button existingButton = realm.where(Button.class).equalTo("id", toggleButtonStateRequest.buttonId).findFirst();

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

    @Subscribe
    public void onButtonEnabledStateRequest(final ButtonEnabledStateRequest buttonEnabledStateRequest) {

        Log.d("Request to '" + (buttonEnabledStateRequest.enabled ? "enable" : "disable") + "' button.");

        Button existingButton = realm.where(Button.class).equalTo("id", buttonEnabledStateRequest.buttonId).findFirst();

        if (null != existingButton) {

            // We're now using this as a simple DTO.. not a DAO..
            Button detachedButton = realm.copyFromRealm(existingButton);

            if (detachedButton.setEnabled(buttonEnabledStateRequest.enabled)) {

                particleCloudHelper.updateButton(detachedButton).subscribe(new CompletableObserver() {
                    @Override
                    public void onSubscribe(Disposable d) {

                    }

                    @Override
                    public void onComplete() {

                    }

                    @Override
                    public void onError(Throwable throwable) {
                        String msg = "Failed to '" + (detachedButton.isEnabled() ? "enabled" : "disable") + "' remote button state.";
                        Log.e(msg, throwable);
                        if (!RBApplication.getInstance().isInBackground()) {
                            Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
                        }

                    }
                });
            }
        }
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        updateProximityStateOfAllButtons();

        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBeaconLostEvent(BeaconLostEvent beaconLostEvent) {
        updateProximityStateOfAllButtons();

        configureProvidersBasedOnSystemStateChange();
    }

    private void updateProximityStateOfAllButtons() {

        Collection<Button> nearbyButtons = Button.getAllNearbyButtons(realm, beaconDao);

        for (Button connectedButton : Button.getAllConnectedButtons(realm)) {

            String desiredState = null;

            final boolean buttonIsNearby = (null != nearbyButtons) && nearbyButtons.contains(connectedButton);

            if (RBApplication.getInstance().isProximalContextEnabled() &&
                RBApplication.getInstance().getAutoModeEnabled() &&
                connectedButton.isAutoMode()) {

                if (buttonIsNearby) {
                    Log.d("Button is nearby... (" + connectedButton + ").");

                    if (!connectedButton.isEnabled() && !connectedButton.isNearby()) {
                        // button is disabled and newly nearby
                        Log.d("AutoMode: Enabling Nearby Button '" + connectedButton + "'...");
                        desiredState = ButtonState.off.name();
                    }
                } else {
                    Log.d("Button is remote...");

                    if (connectedButton.isEnabled() && connectedButton.isNearby()) {
                        // button is enabled and newly remote
                        Log.d("AutoMode: Disabling Remote Button '" + connectedButton + "'...");
                        desiredState = ButtonState.disabled.name();
                    }
                }
            }

            // We're now using this as a simple DTO.. not a DAO..
            Button detachedButton = realm.copyFromRealm(connectedButton);

            boolean buttonUpdateNeeded = false;

            if (null != desiredState) {

                Log.d("Button has state change...");
                detachedButton.setState(desiredState);
                buttonUpdateNeeded = true;
            }

            if (buttonIsNearby != detachedButton.isNearby()) {

                Log.d("Button is newly " + (buttonIsNearby ? "nearby." : "remote."));
                detachedButton.setIsNearby(buttonIsNearby);
                buttonUpdateNeeded = true;
            }

            if (buttonUpdateNeeded) {

                Log.d("Button update needed ...");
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
    }
}