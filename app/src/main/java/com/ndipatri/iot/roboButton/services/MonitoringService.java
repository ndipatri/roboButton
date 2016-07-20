package com.ndipatri.iot.roboButton.services;

import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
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
import com.google.common.primitives.Floats;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.RBModule;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

/**
 * This services ensures we are always scanning for beacons, even if the application is in the
 * background.  This service can be started again and again to change the mode of beacon scanning
 * between foreground and background.
 */

public class MonitoringService extends Service {

    private static RoboLogger Log = new RoboLogger(MonitoringService.class);

    public static final String PROXIMAL_CONTEXT_ENABLED = "proximalContextEnabled";

    public static final String STARTING_STILL_AWARENESS_FENCE_ACTION = "startingStillAction";
    public static final String STOPPING_STILL_AWARENESS_FENCE_ACTION = "startingStillAction";
    public static final String STARTING_STILL_FENCE_KEY = "startingStillFence";
    public static final String STOPPING_STILL_FENCE_KEY = "stoppingStillFence";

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

    protected boolean stillDetectionEnabled = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    SensorManager sensorManager;
    Sensor motionSensor;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        bus.register(this);

        registerForScreenWakeBroadcast();

        setupMotionSensor();
    }

    Float previousValue = null;
    SlidingAverage slidingAverage = new SlidingAverage(50, new AverageListener() {
        @Override
        public void sampleAcquired(float value) {
            Log.d(String.format("Movement update... %f", value));

            if (null == previousValue) {
                previousValue = value;
                return;
            }

            if (Math.abs(previousValue - value)/previousValue > .40) {
                Log.d("Motion detected!");
            }

            previousValue = value;
        }
    });
    protected void setupMotionSensor() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        sensorManager.registerListener(new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent sensorEvent) {
                float[] values = sensorEvent.values;
                slidingAverage.addValue(values[0]);
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int i) {}

        }, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    public interface AverageListener {
        void sampleAcquired(float average);
    }

    private class SlidingAverage {
        AverageListener listener;
        List<Float> values = new ArrayList<>();
        int size;
        int count = 0;

        public SlidingAverage(int size, AverageListener listener) {
            this.size = size;
            this.listener = listener;
        }

        public void addValue(float value) {
            values.add(0, value);
            if (values.size() > size) {
                values.remove(size);
            }
            count++;

            if (count == size) {
                listener.sampleAcquired(getAverage());
                count = 0;
            }
        }

        public Float getAverage() {
            float sum = 0f;
            for (Float value : values) {
                sum += value;
            }

            return sum/size;
        }
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        boolean newStillDetectionEnabled = !RBApplication.getInstance().getAutoModeEnabled();

        if (!stillDetectionEnabled && newStillDetectionEnabled) {
            Log.d("Turning ON Stillness detection.");
            createAwarenessAPIConnection();
        }

        if (stillDetectionEnabled && !newStillDetectionEnabled) {
            Log.d("Turning OFF Stillness detection.");
            unregisterAwarenessAPI();
            destroyAwarenessAPIConnection();
        }

        stillDetectionEnabled = newStillDetectionEnabled;
        Log.d("Stillness detection is " + (stillDetectionEnabled ? "enabled." : "disabled."));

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
            beaconDiscoveryProvider.startBeaconDiscovery();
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
                        stillDetectionEnabled = false;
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
                Log.d(String.format("Received fence update with key=%s.", fenceKey));

                if (TextUtils.equals(fenceState.getFenceKey(), STARTING_STILL_FENCE_KEY)) {
                    switch (fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d(STARTING_STILL_FENCE_KEY + " Fence is true ...");
                            processStillStateChange(true);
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
                            processStillStateChange(false);
                            break;
                        case FenceState.FALSE:
                            Log.d(STOPPING_STILL_FENCE_KEY + " Fence is false ...");
                        case FenceState.UNKNOWN:
                            Log.d(STOPPING_STILL_FENCE_KEY + " Fence is unknown ...");
                            break;
                    }
                }
            }

            protected void processStillStateChange(boolean isUserStill) {
                RBApplication.getInstance().setUserStill(isUserStill);
                bus.post(new UserActivityEvent());

                if (stillDetectionEnabled && isUserStill && !isScreenOn()) {
                    Log.d("Stopping beacon discovery...");
                    beaconDiscoveryProvider.stopBeaconDiscovery();
                } else {
                    Log.d("Starting beacon discovery...");
                    beaconDiscoveryProvider.startBeaconDiscovery();
                }
            }
        };

        createStartingStillFence();
        createStoppingStillFence();
    }

    private void createStartingStillFence() {

        // The AwarenessAPI communicates Fence activity via Broadcast...
        registerReceiver(awarenessBroadcastReceiver, new IntentFilter(STARTING_STILL_AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this,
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
        registerReceiver(awarenessBroadcastReceiver, new IntentFilter(STOPPING_STILL_AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this,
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
            }

            @Override
            public void onFailure(@NonNull Status status) {
                Log.d("Starting and Stopping Fences COULD NOT be removed.");
            }
        });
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

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            bus.post(new UserActivityEvent());

            if (intent.getAction().equals(Intent.ACTION_SCREEN_ON)) {
                Log.d("Screen on!");
                beaconDiscoveryProvider.startBeaconDiscovery();
            }
        }
    };
}
