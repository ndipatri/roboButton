package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

/**
 * This services ensures we are always scanning for beacons, even if the application is in the
 * background.  This service can be started again and again to change the mode of beacon scanning
 * between foreground and background.
 */

public class MonitoringService extends Service {

    private static RoboLogger Log = new RoboLogger(MonitoringService.class);

    @Inject
    BusProvider bus;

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
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        boolean proximalContextEnabled = true;
        if (intent != null) {
            proximalContextEnabled = intent.getBooleanExtra(RBApplication.PROXIMAL_CONTEXT_ENABLED, true);
        }

        if (!proximalContextEnabled) {
            Log.d("Ignoring Proximal Context.  Constantly scanning for buttons.");
            beaconDiscoveryProvider.stopBeaconDiscovery();

            // If monitoring is disabled, we constantly scan for buttons ...
            lightBlueButtonDiscoveryProvider.startButtonDiscovery();
        } else {
            boolean shouldScanForBeacons = true;
            if (intent != null) {
                shouldScanForBeacons = intent.getBooleanExtra(RBApplication.SHOULD_SCAN_FOR_BEACON_PARM, true);
            }

            Log.d("onStartCommand() (shouldScanForBeacons='" + shouldScanForBeacons + "').");

            if (shouldScanForBeacons) {
                beaconDiscoveryProvider.startBeaconDiscovery();
            } else {
                beaconDiscoveryProvider.stopBeaconDiscovery();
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
}
