package com.ndipatri.iot.roboButton.utils;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.text.TextUtils;

import com.android.annotations.NonNull;
import com.android.annotations.Nullable;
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
import com.ndipatri.iot.roboButton.events.UserActivityEvent;

public class StillnessDetector {

    public static final String STARTING_STILL_AWARENESS_FENCE_ACTION = "startingStillAction";
    public static final String STOPPING_STILL_AWARENESS_FENCE_ACTION = "startingStillAction";
    public static final String STARTING_STILL_FENCE_KEY = "startingStillFence";
    public static final String STOPPING_STILL_FENCE_KEY = "stoppingStillFence";

    private static RoboLogger Log = new RoboLogger(StillnessDetector.class);

    private BusProvider bus;

    /**
     * Provides the entry point to Google Play services.
     */
    protected GoogleApiClient googleApiClient;

    /**
     * A receiver for DetectedActivity objects broadcast by the
     * {@code ActivityDetectionIntentService}.
     */
    protected BroadcastReceiver awarenessBroadcastReceiver;

    private Context applicationContext;

    private boolean inMotion = false;

    public StillnessDetector(BusProvider bus, Context applicationContext) {
        this.bus = bus;
        this.bus.register(this);
        this.applicationContext = applicationContext;

        createAwarenessAPIConnection();
    }

    public boolean inMotion() {
        return inMotion;
    }

    private void destroyAwarenessAPIConnection() {
        unregisterAwarenessAPI();
    }

    protected void createAwarenessAPIConnection() {

        Log.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(applicationContext)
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

        awarenessBroadcastReceiver = new BroadcastReceiver() {

            @Override
            public void onReceive(Context context, Intent intent) {
                FenceState fenceState = FenceState.extract(intent);
                String fenceKey = fenceState.getFenceKey();
                Log.d(String.format("Received fence update with key=%s.", fenceKey));

                if (TextUtils.equals(fenceState.getFenceKey(), STARTING_STILL_FENCE_KEY)) {
                    switch (fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d(STARTING_STILL_FENCE_KEY + " Fence is true ...");
                            processInMotionStateChange(true);
                            break;
                        case FenceState.FALSE:
                            Log.d(STARTING_STILL_FENCE_KEY + " Fence is false ...");
                        case FenceState.UNKNOWN:
                            Log.d(STARTING_STILL_FENCE_KEY + " Fence is unknown ...");
                            break;
                    }
                }

                if (TextUtils.equals(fenceState.getFenceKey(), STOPPING_STILL_FENCE_KEY)) {
                    switch (fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d(STOPPING_STILL_FENCE_KEY + " Fence is true ...");
                            processInMotionStateChange(false);
                            break;
                        case FenceState.FALSE:
                            Log.d(STOPPING_STILL_FENCE_KEY + " Fence is false ...");
                        case FenceState.UNKNOWN:
                            Log.d(STOPPING_STILL_FENCE_KEY + " Fence is unknown ...");
                            break;
                    }
                }
            }

            protected void processInMotionStateChange(boolean inMotion) {
                StillnessDetector.this.inMotion = inMotion;
                bus.post(new UserActivityEvent());
            }
        };

        createStartingStillFence();
        createStoppingStillFence();
    }

    private void createStartingStillFence() {

        // The AwarenessAPI communicates Fence activity via Broadcast...
        applicationContext.registerReceiver(awarenessBroadcastReceiver, new IntentFilter(STARTING_STILL_AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent = PendingIntent.getBroadcast(applicationContext,
                0,
                new Intent(STARTING_STILL_AWARENESS_FENCE_ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT);

        AwarenessFence stillFence = DetectedActivityFence.starting(DetectedActivityFence.STILL);

        FenceUpdateRequest fenceUpdateRequest = new FenceUpdateRequest.Builder()
                .addFence(STARTING_STILL_FENCE_KEY, stillFence, pendingIntent)
                .build();

        // Register for fence updates fence with our PendingIntent...
        PendingResult fencePendingResult = Awareness.FenceApi.updateFences(googleApiClient, fenceUpdateRequest);

        fencePendingResult.setResultCallback(new ResultCallback<Status>() {
            @Override
            public void onResult(@NonNull Status status) {
                if (status.isSuccess()) {
                    Log.d("StillStarting Fence was successfully registered.");
                } else {
                    Log.d("StillStarting Fence could not be registered: " + status);
                }
            }
        });
    }

    private void createStoppingStillFence() {

        // The AwarenessAPI communicates Fence activity via Broadcast...
        applicationContext.registerReceiver(awarenessBroadcastReceiver, new IntentFilter(STOPPING_STILL_AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent = PendingIntent.getBroadcast(applicationContext,
                0,
                new Intent(STOPPING_STILL_AWARENESS_FENCE_ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT);

        AwarenessFence stillFence = DetectedActivityFence.stopping(DetectedActivityFence.STILL);

        FenceUpdateRequest fenceUpdateRequest = new FenceUpdateRequest.Builder()
                .addFence(STOPPING_STILL_FENCE_KEY, stillFence, pendingIntent)
                .build();

        // Register for fence updates fence with our PendingIntent...
        PendingResult fencePendingResult = Awareness.FenceApi.updateFences(googleApiClient, fenceUpdateRequest);

        fencePendingResult.setResultCallback(new ResultCallback<Status>() {
            @Override
            public void onResult(@NonNull Status status) {
                if (status.isSuccess()) {
                    Log.d("StillStopping Fence was successfully registered.");
                } else {
                    Log.d("StillStopping Fence could not be registered: " + status);
                }
            }
        });
    }

    private void unregisterAwarenessAPI() {
        Awareness.FenceApi.updateFences(
                googleApiClient,
                new FenceUpdateRequest.Builder()
                        .removeFence(STARTING_STILL_FENCE_KEY)
                        .removeFence(STOPPING_STILL_FENCE_KEY)
                        .build()).setResultCallback(new ResultCallbacks<Status>() {
            @Override
            public void onSuccess(@NonNull Status status) {
                Log.d("Starting and Stopping Fences successfully removed.");
                googleApiClient.disconnect();
            }

            @Override
            public void onFailure(@NonNull Status status) {
                Log.d("Starting and Stopping Fences COULD NOT be removed.");
            }
        });
    }
}
