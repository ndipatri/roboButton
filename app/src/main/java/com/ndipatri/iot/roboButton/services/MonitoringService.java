package com.ndipatri.iot.roboButton.services;

import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.text.TextUtils;

import com.google.android.gms.awareness.Awareness;
import com.google.android.gms.awareness.fence.AwarenessFence;
import com.google.android.gms.awareness.fence.DetectedActivityFence;
import com.google.android.gms.awareness.fence.FenceState;
import com.google.android.gms.awareness.fence.FenceUpdateRequest;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.common.api.PendingResult;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.ResultCallbacks;
import com.google.android.gms.common.api.Status;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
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

    public static final String AWARENESS_FENCE_ACTION = "awarenessFenceAction";
    public static final String STILL_FENCE_KEY = "stillFence";

    @Inject
    BusProvider bus;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    /**
     * A receiver for DetectedActivity objects broadcast by the
     * {@code ActivityDetectionIntentService}.
     */
    protected BroadcastReceiver awarenessBroadcastReceiver;

    /**
     * Provides the entry point to Google Play services.
     */
    protected GoogleApiClient googleApiClient;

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

        createAwarenessAPIConnection();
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
        
        unregisterAwarenessAPI();
        destroyAwarenessAPIConnection();

        bus.post(new MonitoringServiceDestroyedEvent());
        bus.unregister(this);
    }

    private void destroyAwarenessAPIConnection() {
        googleApiClient.disconnect();
    }

    protected void createAwarenessAPIConnection() {

        Log.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(this)
                .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                    @Override
                    public void onConnected(@Nullable Bundle bundle) {
                        Log.d("GoogleClient connection successful.");
                        initializeAwarenessAPI();
                    }

                    @Override
                    public void onConnectionSuspended(int i) {
                        // The connection to Google Play services was lost for some reason. We call connect() to
                        // attempt to re-establish the connection.
                        Log.d("GoogleClient connection suspended");
                        googleApiClient.connect();
                    }
                })
                .addOnConnectionFailedListener(new GoogleApiClient.OnConnectionFailedListener() {
                    @Override
                    public void onConnectionFailed(@NonNull ConnectionResult connectionResult) {
                        Log.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.getErrorCode());
                    }
                })
                .addApi(Awareness.API)
                .build();

        if (!googleApiClient.isConnected()) {
            if (!googleApiClient.isConnecting()) {
                googleApiClient.connect();
            }
        }
    }

    protected void initializeAwarenessAPI() {

        this.awarenessBroadcastReceiver = new BroadcastReceiver() {

            @Override
            public void onReceive(Context context, Intent intent) {
                FenceState fenceState = FenceState.extract(intent);
                String fenceKey = fenceState.getFenceKey();
                Log.d(String.format("Received fence update with key={}.", fenceKey));

                if (TextUtils.equals(fenceState.getFenceKey(), STILL_FENCE_KEY)) {
                    boolean isUserStill = false;

                    switch (fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d("User is still ...");
                            isUserStill = true;
                            break;
                        case FenceState.FALSE:
                            Log.d("User is moving ...");
                            isUserStill = false;
                        case FenceState.UNKNOWN:
                            Log.d("Motion stat is unknown...");
                            break;
                    }

                    RBApplication.getInstance().setUserStill(isUserStill);

                    bus.post(new UserActivityEvent());

                    // NJD TODO - need to add 'isCharging()'
                    if (isUserStill && !isScreenOn()) {
                        beaconDiscoveryProvider.stopBeaconDiscovery();
                    } else {
                        beaconDiscoveryProvider.startBeaconDiscovery();
                    }
                }
            }
        };

        // The AwarenessAPI communicates Fence activity via Broadcast...
        registerReceiver(awarenessBroadcastReceiver, new IntentFilter(AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this,
                0,
                new Intent(AWARENESS_FENCE_ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT);

        AwarenessFence stillFence = DetectedActivityFence.starting(DetectedActivityFence.STILL);

        FenceUpdateRequest fenceUpdateRequest = new FenceUpdateRequest.Builder()
                .addFence(STILL_FENCE_KEY,
                        stillFence,
                        pendingIntent)
                .build();

        // Register for fence updates fence with our PendingIntent...
        PendingResult fencePendingResult = Awareness.FenceApi.updateFences(googleApiClient, fenceUpdateRequest);

        fencePendingResult.setResultCallback(new ResultCallback<Status>() {
            @Override
            public void onResult(@NonNull Status status) {
                if (status.isSuccess()) {
                    Log.d("Fence was successfully registered.");
                } else {
                    Log.d("Fence could not be registered: " + status);
                }
            }
        });
    }

    private void unregisterAwarenessAPI() {
        Awareness.FenceApi.updateFences(
                googleApiClient,
                new FenceUpdateRequest.Builder()
                        .removeFence(STILL_FENCE_KEY)
                        .build()).setResultCallback(new ResultCallbacks<Status>() {
            @Override
            public void onSuccess(@NonNull Status status) {
                Log.d("Fence " + STILL_FENCE_KEY + " successfully removed.");
            }

            @Override
            public void onFailure(@NonNull Status status) {
                Log.d("Fence " + STILL_FENCE_KEY + " COULD NOT be removed.");
            }
        });
    }

    protected boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
    }
}
