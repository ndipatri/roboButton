package com.ndipatri.iot.roboButton;

import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.text.TextUtils;

import com.facebook.stetho.Stetho;
import com.google.android.gms.awareness.Awareness;
import com.google.android.gms.awareness.fence.AwarenessFence;
import com.google.android.gms.awareness.fence.DetectedActivityFence;
import com.google.android.gms.awareness.fence.FenceState;
import com.google.android.gms.awareness.fence.FenceUpdateRequest;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.common.api.PendingResult;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.Status;
import com.google.api.client.repackaged.com.google.common.base.Strings;
import com.ndipatri.iot.roboButton.dagger.ObjectGraph;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.services.MonitoringService;
import com.ndipatri.iot.roboButton.utils.ActivityWatcher;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

/**
 * This application singleton is currently responsible for three things:
 *
 * 1. Reset the state of any Button previously discovered by this application.
 *
 * 2. Registers ActivityWatcher callbacks so we can track when this application is no longer visible
 *    to the user (aka 'backgrounded'). This is when the last resume Activity is paused.  We also
 *    track when the first Activity is resumed (aka 'foregrounded').  In either situation, we emit
 *    an 'ApplicationFocusChangeEvent' event on the Otto bus.
 *
 * 3. Start/Update the MonitoringService when the 'backgrounded' state of the application changes.
 *
 * 4. Clears out all notifications when our app is foregrounded.
 *
 * 5. Provide access API for storing/retrieving SharedPreferences.
 *
 * 6. Maintain the root Dagger object graph and provide access for other objects to inject themselves into
 *    this graph.
 */
public class RBApplication extends Application {

    private static RoboLogger Log = new RoboLogger(RBApplication.class);

    public static final String APPLICATION_PREFS = "RoboButton.prefs";

    public static final String AWARENESS_FENCE_ACTION = "awarenessFenceAction";
    public static final String MOVEMENT_FENCE_KEY = "movementFence";
    public static final String STILL_FENCE_KEY = "stillFence";

    /**
     * A receiver for DetectedActivity objects broadcast by the
     * {@code ActivityDetectionIntentService}.
     */
    protected BroadcastReceiver awarenessBroadcastReceiver;

    // This is useful for knowing when to send/clear-out notifications
    private boolean inBackground = true;

    private boolean isUserMoving = true;

    public static final String SHOULD_SCAN_FOR_BEACON_PARM = "shouldScanForBeacons";
    public static final String PROXIMAL_CONTEXT_ENABLED = "proximalContextEnabled";

    /**
     * Provides the entry point to Google Play services.
     */
    protected GoogleApiClient googleApiClient;

    private ObjectGraph graph;

    private static RBApplication instance = null;
    // endregion

    public RBApplication() {
        instance = this;
    }

    @Inject
    BusProvider bus;

    @Inject
    ButtonDao buttonDao;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    NotificationHelper notificationHelper;

    @Override
    public void onCreate() {
        super.onCreate();

        getGraph().inject(this);

        enableStetho();

        // We need to reset the monitored state of all buttons...
        buttonDao.clearStateOfAllButtons();

        ActivityWatcher activityWatcher = new ActivityWatcher();
        activityWatcher.registerActivityWatcherCallbacks(new ActivityWatcher.ActivityWatcherCallbacks() {

            @Override
            public void onAnyActivityResumed(Class activityClass) {

                if (inBackground) {
                    inBackground = false;
                    onForeground();
                }
            }

            @Override
            public void onLastActivityPaused() {
                inBackground = true;
                onBackground();
            }
        });
        registerActivityLifecycleCallbacks(activityWatcher);

        createAwarenessAPIConnection();

        registerForScreenWakeBroadcast();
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
                Log.d("Received fence update...");
                FenceState fenceState = FenceState.extract(intent);

                if (TextUtils.equals(fenceState.getFenceKey(), MOVEMENT_FENCE_KEY)) {
                    switch(fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d("User is moving ...");
                            isUserMoving = true;
                            break;
                        case FenceState.FALSE:
                            Log.d("User is not moving ...");
                            isUserMoving = false;
                        case FenceState.UNKNOWN:
                            Log.d("Motion stat is unknown...");
                            break;
                    }
                } else
                if (TextUtils.equals(fenceState.getFenceKey(), STILL_FENCE_KEY)) {
                    switch(fenceState.getCurrentState()) {
                        case FenceState.TRUE:
                            Log.d("User is still ...");
                            isUserMoving = false;
                            break;
                        case FenceState.FALSE:
                            Log.d("User is moving ...");
                            isUserMoving = true;
                        case FenceState.UNKNOWN:
                            Log.d("Motion stat is unknown...");
                            break;
                    }
                }

                bus.post(new UserActivityEvent());
                // NJD TODO - need to add 'isCharging()'
                updateMonitoringService(isUserMoving || isScreenOn());
            }
        };

        // The AwarenessAPI communicates Fence activity via Broadcast...
        registerReceiver(awarenessBroadcastReceiver, new IntentFilter(AWARENESS_FENCE_ACTION));

        // Create PendingIntent for our Awareness Fence action...
        PendingIntent pendingIntent= PendingIntent.getBroadcast(this,
                                                                0,
                                                                new Intent(AWARENESS_FENCE_ACTION),
                                                                PendingIntent.FLAG_UPDATE_CURRENT);

        AwarenessFence onFootFence = DetectedActivityFence.during(DetectedActivityFence.ON_FOOT);
        AwarenessFence tiltingFence = DetectedActivityFence.during(DetectedActivityFence.TILTING);
        AwarenessFence movementFence = AwarenessFence.or(onFootFence, tiltingFence);

        AwarenessFence stillFence = DetectedActivityFence.during(DetectedActivityFence.STILL);

        FenceUpdateRequest fenceUpdateRequest = new FenceUpdateRequest.Builder()
                .addFence(MOVEMENT_FENCE_KEY,
                          movementFence,
                          pendingIntent)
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

    private void enableStetho() {
        if (isFlavorStubs()) {
            Stetho.initialize(
                    Stetho.newInitializerBuilder(this)
                            .enableDumpapp(
                                    Stetho.defaultDumperPluginsProvider(this))
                            .enableWebKitInspector(
                                    Stetho.defaultInspectorModulesProvider(this))
                            .build());
        }
    }

    public void setGraph(ObjectGraph graph) {
        this.graph = graph;
    }

    public synchronized ObjectGraph getGraph() {
        if (graph == null) {
            graph = ObjectGraph.Initializer.init(this);
        }

        return graph;
    }

    public synchronized void clearGraph() {
        graph = null;
    }

    public static RBApplication getInstance() {
        return instance;
    }

    public boolean isBackgrounded() {
        return inBackground;
    }

    protected boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
    }

    public boolean isUserMoving() {
        return isUserMoving;
    }

    protected void onForeground() {
        Log.d("Application foregrounded...");

        notificationHelper.clearAllNotifications();
        bus.post(new ApplicationFocusChangeEvent(false));
    }

    protected void onBackground() {
        Log.d("Application backgrounded...");

        bus.post(new ApplicationFocusChangeEvent(true));
    }

    protected void setPreference(final String key, final int value) {
        SharedPreferences preferences = getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE);
        preferences.edit().putInt(key, value).apply();
    }

    protected void setPreference(final String key, final boolean value) {
        SharedPreferences preferences = getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE);
        preferences.edit().putBoolean(key, value).apply();
    }

    protected void setPreference(final String key, final String value) {
        SharedPreferences preferences = getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE);
        preferences.edit().putString(key, value).apply();
    }

    protected String getStringPreference(final String key, final String defaultValue) {
        return getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE).getString(key, defaultValue);
    }

    protected boolean getBooleanPreference(final String key, final boolean defaultValue) {
        return getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE).getBoolean(key, defaultValue);
    }

    protected int getIntegerPreference(final String key, final int defaultValue) {
        return getSharedPreferences(APPLICATION_PREFS, Context.MODE_PRIVATE).getInt(key, defaultValue);
    }

    public boolean getAutoModeEnabled() {
        return getBooleanPreference("AUTO_MODE_ENABLED_FLAG", getResources().getBoolean(R.bool.auto_mode_enabled_default));
    }

    public void setGoogleAccountForOAuth(final String googleAccount) {
        setPreference("GOOGLE_ACCOUNT_FOR_OAUTH", googleAccount);
    }

    public void clearGoogleAccountForOAuth() {
        setPreference("GOOGLE_ACCOUNT_FOR_OAUTH", null);
    }

    public String getGoogleAccountForOAuth() {
        return getStringPreference("GOOGLE_ACCOUNT_FOR_OAUTH", null);
    }

    public boolean hasGoogleAccountForOAuth() {
        return !Strings.isNullOrEmpty(getStringPreference("GOOGLE_ACCOUNT_FOR_OAUTH", null));
    }

    public void setAutoModeEnabled(final boolean autoModeEnabledFlag) {
        setPreference("AUTO_MODE_ENABLED_FLAG", autoModeEnabledFlag);
    }

    public boolean getProximalContextEnabled() {
        return getBooleanPreference("PROXIMAL_CONTEXT_ENABLED_FLAG", getResources().getBoolean(R.bool.proximal_context_enabled_default));
    }

    public void setProximalContextEnabled(final boolean proximalContextEnabledFlag) {
        setPreference("PROXIMAL_CONTEXT_ENABLED_FLAG", proximalContextEnabledFlag);

        if (!proximalContextEnabledFlag)  {
                final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
                buttonDiscoveryServiceIntent.putExtra(PROXIMAL_CONTEXT_ENABLED, false);
                startService(buttonDiscoveryServiceIntent);
        }
    }

    public void updateMonitoringService(boolean shouldScanForBeacons) {

        // Don't even bother starting service if BT isn't running.. The main activity will try to convince user to
        // do otherwise, and if so, will start the service manually at that time.

       if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
            buttonDiscoveryServiceIntent.putExtra(SHOULD_SCAN_FOR_BEACON_PARM, shouldScanForBeacons);
            startService(buttonDiscoveryServiceIntent);
        }
    }

    public static final String FLAVOR_STUBS = "emulatorStubs";
    public static final String FLAVOR_MOCK = "emulatorMocks";
    public static final String FLAVOR_LIVE = "live";
    public static final String FLAVOR_PREFIX_WITH_SSL_PROXY = "WithSSLProxy";

    public static boolean isFlavorLive() {
        return BuildConfig.FLAVOR.contains(FLAVOR_LIVE);
    }

    public static boolean isFlavorStubs() {
        return BuildConfig.FLAVOR.contains(FLAVOR_STUBS);
    }

    public static boolean isFlavorMocks() {
        return BuildConfig.FLAVOR.contains(FLAVOR_MOCK);
    }

    public static boolean isFlavorTypeWithSSLProxy() {
        return BuildConfig.FLAVOR.contains(FLAVOR_PREFIX_WITH_SSL_PROXY);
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
                updateMonitoringService(true);
            }
        }
    };
}
