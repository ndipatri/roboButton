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
import android.support.v4.content.LocalBroadcastManager;

import com.facebook.stetho.Stetho;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.Status;
import com.google.android.gms.location.ActivityRecognition;
import com.google.android.gms.location.DetectedActivity;
import com.google.api.client.repackaged.com.google.common.base.Strings;
import com.ndipatri.iot.roboButton.dagger.ObjectGraph;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.services.DetectedUserActivitiesIntentService;
import com.ndipatri.iot.roboButton.services.MonitoringService;
import com.ndipatri.iot.roboButton.utils.ActivityWatcher;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.UserActivityConstants;

import java.util.ArrayList;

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
public class RBApplication extends Application
                                implements GoogleApiClient.ConnectionCallbacks,
                                           GoogleApiClient.OnConnectionFailedListener,
                                           ResultCallback<Status> {

    private static RoboLogger Log = new RoboLogger(RBApplication.class);

    public static final String APPLICATION_PREFS = "RoboButton.prefs";

    /**
     * A receiver for DetectedActivity objects broadcast by the
     * {@code ActivityDetectionIntentService}.
     */
    protected ActivityDetectionBroadcastReceiver activityDetectionBroadcastReceiver;

    // This is useful for knowing when to send/clear-out notifications
    private boolean inBackground = true;

    // This is useful to know when we should scan for nearby beacons
    public static final String USER_IS_IDLE = "user_is_idle";

    // This is purely a function of user activity (e.g. biking, running, still, etc.)
    protected boolean isUserStill = false;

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

        buildGoogleApiClient();
        if (!googleApiClient.isConnected()) {
            if (!googleApiClient.isConnecting()) {
                googleApiClient.connect();
            }
        }

        this.activityDetectionBroadcastReceiver = new ActivityDetectionBroadcastReceiver();

        // Register the broadcast receiver that informs this activity of the DetectedActivity
        // object broadcast sent by the intent service.
        LocalBroadcastManager.getInstance(this).registerReceiver(activityDetectionBroadcastReceiver,
                new IntentFilter(UserActivityConstants.BROADCAST_ACTION));

        registerForScreenWakeBroadcast();
    }

    /**
     * Builds a GoogleApiClient. Uses the {@code #addApi} method to request the
     * ActivityRecognition API.
     */
    protected synchronized void buildGoogleApiClient() {
        Log.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(this)
                .addConnectionCallbacks(this)
                .addOnConnectionFailedListener(this)
                .addApi(ActivityRecognition.API)
                .build();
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

    /**
     * This indicates a user is still and not interacting with their phone....
     *
     * @return
     */
    public boolean isUserIdle() {
        return isUserStill && !isScreenOn();
    }

    public boolean isUserStill() {
        return isUserStill;
    }

    protected boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        //noinspection deprecation
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
    }

    protected void onForeground() {
        Log.d("Application foregrounded...");

        foregroundBluetoothMonitoringService();
        notificationHelper.clearAllNotifications();
        postApplicationForegroundedEvent();
    }

    protected void foregroundBluetoothMonitoringService() {
        updateMonitoringService();
    }

    // NJD TODO - Currently this event is not being subscribed .. but it's useful info
    // for future feature, so i'm leaving it in for now...
    protected void postApplicationForegroundedEvent() {
        bus.post(new ApplicationFocusChangeEvent(false));
    }

    protected void onBackground() {
        Log.d("Application backgrounded...");

        backgroundBluetoothMonitoringService();
        postApplicationBackgroundedEvent();
    }

    protected void backgroundBluetoothMonitoringService() {
        updateMonitoringService();
    }

    protected void postApplicationBackgroundedEvent() {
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

        RBApplication.getInstance().updateMonitoringService();
    }

    public void updateMonitoringService() {

        // Don't even bother starting service if BT isn't running.. The main activity will try to convince user to
        // do otherwise, and if so, will start the service manually at that time.

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
            buttonDiscoveryServiceIntent.putExtra(USER_IS_IDLE, isUserIdle());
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

    /**
     * Receiver for intents sent by DetectedActivitiesIntentService via a sendBroadcast().
     * Receives a list of one or more DetectedActivity objects associated with the current state of
     * the device.
     */
    public class ActivityDetectionBroadcastReceiver extends BroadcastReceiver {

        @Override
        public void onReceive(Context context, Intent intent) {
            ArrayList<DetectedActivity> updatedActivities =
                    intent.getParcelableArrayListExtra(UserActivityConstants.ACTIVITY_EXTRA);

            Log.d("Updated activities: " + updatedActivities);

            // The activities are ordered by confidence.  The first is the highest confidence.

            if (updatedActivities.size() > 0 &&
                DetectedActivity.STILL == updatedActivities.get(0).getType() &&
                updatedActivities.get(0).getConfidence() >= 90) {

                Log.d("User is still ...");
                isUserStill = true;
            } else {
                Log.d("User is moving ...");
                isUserStill = false;
            }

            bus.post(new UserActivityEvent());
            updateMonitoringService();
        }
    }

    /**
     * Runs when a GoogleApiClient object successfully connects.
     */
    @Override
    public void onConnected(Bundle connectionHint) {
        Log.d("Connected to GoogleApiClient");
        requestActivityUpdates();
    }

    @Override
    public void onConnectionFailed(ConnectionResult result) {
        // Refer to the javadoc for ConnectionResult to see what error codes might be returned in
        // onConnectionFailed.
        Log.d("Connection failed: ConnectionResult.getErrorCode() = " + result.getErrorCode());
    }

    @Override
    public void onConnectionSuspended(int cause) {
        // The connection to Google Play services was lost for some reason. We call connect() to
        // attempt to re-establish the connection.
        Log.d("Connection suspended");
        googleApiClient.connect();
    }

    /**
     * Registers for activity recognition updates using
     * {@link com.google.android.gms.location.ActivityRecognitionApi#requestActivityUpdates} which
     * returns a {@link com.google.android.gms.common.api.PendingResult}. Since this activity
     * implements the PendingResult interface, the activity itself receives the callback, and the
     * code within {@code onResult} executes. Note: once {@code requestActivityUpdates()} completes
     * successfully, the {@code DetectedActivitiesIntentService} starts receiving callbacks when
     * activities are detected.
     */
    public void requestActivityUpdates() {
        ActivityRecognition.ActivityRecognitionApi.requestActivityUpdates(
                googleApiClient,
                UserActivityConstants.DETECTION_INTERVAL_IN_MILLISECONDS,
                getActivityDetectionPendingIntent()
        ).setResultCallback(this);
    }

    /*
     * Gets a PendingIntent to be sent for each activity detection.
     */
    private PendingIntent getActivityDetectionPendingIntent() {
        Intent intent = new Intent(this, DetectedUserActivitiesIntentService.class);

        // We use FLAG_UPDATE_CURRENT so that we get the same pending intent back when calling
        // requestActivityUpdates() and removeActivityUpdates().
        return PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /**
     * Runs when the result of calling requestActivityUpdates() and removeActivityUpdates() becomes
     * available. Either method can complete successfully or with an error.
     *
     * @param status The Status returned through a PendingIntent when requestActivityUpdates()
     *               or removeActivityUpdates() are called.
     */
    public void onResult(Status status) {
        if (status.isSuccess()) {
            Log.d("Registered for user activity");
        } else {
            Log.d("Failed to register for user activity");
        }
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
            Log.d("onReceive()");

            bus.post(new UserActivityEvent());
            updateMonitoringService();
        }
    };
}
