package com.ndipatri.iot.roboButton;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;

import com.facebook.stetho.Stetho;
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

    // This is useful for knowing when to send/clear-out notifications
    private boolean inBackground = true;

    public static final String SHOULD_SCAN_FOR_BEACON_PARM = "shouldScanForBeacons";
    public static final String PROXIMAL_CONTEXT_ENABLED = "proximalContextEnabled";

    private ObjectGraph graph;

    private boolean isUserStill;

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

        registerForScreenWakeBroadcast();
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

    public boolean isUserStill() {
        return isUserStill;
    }

    public void setUserStill(boolean isUserStill) {
        this.isUserStill = isUserStill;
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
