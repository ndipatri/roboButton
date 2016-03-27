package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;

import javax.inject.Inject;

/**
 * This services ensures we are always scanning for beacons, even if the application is in the
 * background.  This service can be started again and again to change the mode of beacon scanning
 * between foreground and background.
 */

public class MonitoringService extends Service {

    public static final String TAG = MonitoringService.class.getCanonicalName();

    public static final String RUN_IN_BACKGROUND = "run_in_background";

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

        Log.d(TAG, "onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        bus.register(this);
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d(TAG, "Starting.");
        boolean runInBackground = false;

        if (intent != null) {
            runInBackground = intent.getBooleanExtra(RUN_IN_BACKGROUND, false);
        }

        Log.d(TAG, "onStartCommand() (runInBackground='" + runInBackground + "').");

        beaconDiscoveryProvider.startBeaconDiscovery(runInBackground);

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d(TAG, "onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        lightBlueButtonDiscoveryProvider.stopButtonDiscovery();

        bus.post(new MonitoringServiceDestroyedEvent());
        bus.unregister(this);
    }
}
