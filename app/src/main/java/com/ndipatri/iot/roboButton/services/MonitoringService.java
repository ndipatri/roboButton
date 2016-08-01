package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.stillness.StillnessDetector;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

/**
 * This services ensures we are always scanning for beacons, even if the application is in the
 * background.  This service can be started again and again to change the mode of beacon scanning
 * between foreground and background.
 */

public class MonitoringService extends Service {

    private static RoboLogger Log = new RoboLogger(MonitoringService.class);

    public static final String PROXIMAL_CONTEXT_ENABLED = "proximalContextEnabled";

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    @Named(RBModule.LIGHTBLUE_BUTTON)
    protected ButtonDiscoveryProvider lightBlueButtonDiscoveryProvider;

    private boolean screenOn = true;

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
        boolean proximalContextEnabled = true;
        if (intent != null) {
            proximalContextEnabled = intent.getBooleanExtra(PROXIMAL_CONTEXT_ENABLED, true);
        }

        if (!proximalContextEnabled) {
            Log.d("Ignoring Proximal Context.  Constantly scanning for buttons.");
            beaconDiscoveryProvider.stopBeaconDiscovery();

            // If monitoring is disabled, we constantly scan for buttons ...
            lightBlueButtonDiscoveryProvider.startButtonDiscovery();
        } else {
            Log.d("Starting beacon discovery...");
            if (stillnessDetector.inMotion() || screenOn) {
                beaconDiscoveryProvider.startBeaconDiscovery();
            }
        }

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        lightBlueButtonDiscoveryProvider.stopButtonDiscovery();
        
        bus.post(new MonitoringServiceDestroyedEvent());
        bus.unregister(this);
    }

    protected boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        this.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    @Subscribe
    public void onUserActivityEvent(UserActivityEvent userActivityEvent) {

        if (screenOn) {
            Log.d("Screen is on.. Ignoring user motion and scanning for beacons.");
            beaconDiscoveryProvider.startBeaconDiscovery();
        } else {
            if (!stillnessDetector.inMotion()) {
                Log.d("User is still.. stopping beacon scanning...");
                beaconDiscoveryProvider.stopBeaconDiscovery();
            } else {
                Log.d("User is in motion.. starting beacon scanning...");
                beaconDiscoveryProvider.startBeaconDiscovery();
            }
        }
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            if (intent.getAction().equals(Intent.ACTION_SCREEN_ON)) {
                Log.d("Screen on!");
                screenOn = true;
                beaconDiscoveryProvider.startBeaconDiscovery();
            } else {
                screenOn = false;
            }

            bus.post(new UserActivityEvent());
        }
    };
}
