package com.ndipatri.roboButton.services;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.ButtonDiscoveryManager;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;
import com.ndipatri.roboButton.utils.NotificationHelper;
import com.squareup.otto.Subscribe;

import java.util.List;

import javax.inject.Inject;

/**
 * This service constantly monitors for a nearby beacon EddystoneBeacon.  If it finds one, it then tries to discover a nearby
 * Button.  If it finds one, it then spawns a ButtonCommunicator object which is responsible for communicating with
 * the Button.
 * <p/>
 * Once the ButtonCommunicator exists, this service does not search for any more Buttons,
 * but it continues to scan for nearby Beacons to detect when we've left a beacon EddystoneBeacon.
 * <p/>
 * Upon leaving a EddystoneBeacon, an existing ButtonCommunicator is destroyed, thus ending communications with the Button.
 * <p/>
 * The Service is purely driven by external events:
 */
public class MonitoringService extends Service {

    public static final String TAG = MonitoringService.class.getCanonicalName();

    public static final String RUN_IN_BACKGROUND = "run_in_background";

    protected boolean runInBackground = false;

    public static final String SHOULD_TOGGLE_FLAG = "should_toggle_flag";
    public static final String BUTTON_ID = "button_id";

    private final IBinder binder = new LocalBinder();

    @Inject
    BusProvider bus;

    @Inject
    ButtonDao buttonDao;

    @Inject
    BeaconDao beaconDao;

    @Inject
    NotificationHelper notificationHelper;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ButtonDiscoveryManager buttonDiscoveryManager;

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d(TAG, "onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        bus.register(this);

        // We need to reset the monitored state of all buttons...
        buttonDao.clearStateOfAllButtons();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d(TAG, "onDestroy()");

        stopRegionDiscovery();
        stopButtonDiscovery();

        bus.post(new MonitoringServiceDestroyedEvent());
        bus.unregister(this);
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d(TAG, "Starting.");
        boolean newRunInBackground = false;

        if (intent != null) {
            if (intent.getBooleanExtra(SHOULD_TOGGLE_FLAG, false)) {
                String buttonId = intent.getStringExtra(MonitoringService.BUTTON_ID);
                Log.d(TAG, "Toggling.");
                bus.post(new ToggleButtonStateRequest(buttonId));

                return START_STICKY;
            }

            newRunInBackground = intent.getBooleanExtra(RUN_IN_BACKGROUND, false);
        }

        if (!newRunInBackground) {
            notificationHelper.clearAllNotifications();
        }

        runInBackground = newRunInBackground;

        Log.d(TAG, "onStartCommand() (runInBackground='" + runInBackground + "').");

        beaconDiscoveryProvider.startBeaconDiscovery(runInBackground);

        return START_STICKY;
    }


    @Subscribe
    public void onRegionFound(BeaconFoundEvent beaconFoundEvent) {

        Log.d(TAG, "RegionFound: ('" + beaconFoundEvent.getEddystoneBeacon().toString() + "'.)");

        // Make sure at last one beacon is present ...
        List<EddystoneBeacon> beacons = beaconDao.getBeacons();
        if (beacons != null && !beacons.isEmpty()) {
            if (notCommunicatingWithButtons()) {
                Log.d(TAG, ".. currently not talking to a button, so let's look for one!");
                startButtonDiscovery();
            }
        }
    }

    @Subscribe
    public void onRegionLost(BeaconLostEvent beaconLostEvent) {

        Log.d(TAG, "RegionLost: ('" + beaconLostEvent.getEddystoneBeacon().toString() + "'.)");

        // See if all beacons have been lost...
        List<EddystoneBeacon> beacons = beaconDao.getBeacons();
        if (beacons == null || beacons.isEmpty()) {
            stopButtonDiscovery();
        }
    }

    protected void stopRegionDiscovery() {
        beaconDiscoveryProvider.stopBeaconDiscovery();
    }

    protected void startButtonDiscovery() {
        buttonDiscoveryManager.startButtonDiscovery();
    }

    private void stopButtonDiscovery() {
        buttonDiscoveryManager.stopButtonDiscovery();
    }

    protected boolean notCommunicatingWithButtons() {
        List<Button> communicatingButtons = buttonDao.getCommunicatingButtons();
        return (communicatingButtons == null || communicatingButtons.isEmpty());
    }

    public class LocalBinder extends Binder {
        @SuppressWarnings("unused")
        MonitoringService getService() {
            return MonitoringService.this;
        }
    }
}
