package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.events.StopAllButtonCommunicationsEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.stillness.StillnessDetector;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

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
    @Named(RBModule.LIGHTBLUE_BUTTON)
    protected ButtonDiscoveryProvider lightBlueButtonDiscoveryProvider;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        bus.register(this);

        registerForScreenWakeBroadcast();
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d("onStartCommand()");

        configureProvidersBasedOnSystemStateChange();

        return START_STICKY;
    }

    protected void configureProvidersBasedOnSystemStateChange() {

        boolean shouldSearchForButtons = false;
        boolean shouldSearchForBeacons = false;
        boolean isScreenOn = RBApplication.getInstance().isScreenOn();

        if (!RBApplication.getInstance().getProximalContextEnabled()) {
            // When ProximalContext is disabled ...

            if (isScreenOn) {

                // and screen is on ...
                shouldSearchForButtons = true;
            }
        } else {

            // When ProximalContext is enabled ...

            if (isScreenOn || stillnessDetector.inMotion()) {

                // and screen is on or we're moving ...
                if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
                    shouldSearchForBeacons = true;
                }

                Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                boolean isBeaconNearby = closestBeaconOptional.isPresent();
                if (isBeaconNearby) {
                    // and we're near a beacon...
                    shouldSearchForButtons = true;
                }
            }
        }

        if (shouldSearchForButtons) {
            lightBlueButtonDiscoveryProvider.startButtonDiscovery();
        } else {
            lightBlueButtonDiscoveryProvider.stopButtonDiscovery();
        }

        if (shouldSearchForBeacons) {
            beaconDiscoveryProvider.startBeaconDiscovery();
        } else {
            beaconDiscoveryProvider.stopBeaconDiscovery();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        lightBlueButtonDiscoveryProvider.stopButtonDiscovery();
        
        bus.post(new StopAllButtonCommunicationsEvent());
        bus.unregister(this);
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        this.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            bus.post(new UserActivityEvent());
        }
    };

    @Subscribe
    public void onUserActivityEvent(UserActivityEvent userActivityEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBeaconFound(BeaconFoundEvent beaconFoundEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBeaconLost(BeaconLostEvent beaconLostEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBluetoothStateChange(BluetoothStateChangeEvent event) {
        configureProvidersBasedOnSystemStateChange();
    }
}
