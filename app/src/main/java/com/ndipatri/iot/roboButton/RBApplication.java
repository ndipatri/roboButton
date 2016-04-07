package com.ndipatri.iot.roboButton;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.facebook.stetho.Stetho;
import com.ndipatri.iot.roboButton.dagger.ObjectGraph;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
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

    // eddystoneBeacon localVars
    private boolean inBackground = true;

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
    BeaconDao beaconDao;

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

        foregroundBluetoothMonitoringService();
        notificationHelper.clearAllNotifications();
        postApplicationForegroundedEvent();
    }

    protected void foregroundBluetoothMonitoringService() {
        startMonitoringService(false);
    }

    protected void postApplicationForegroundedEvent() {
        bus.post(new ApplicationFocusChangeEvent(false));
    }

    protected void onBackground() {
        Log.d("Application backgrounded...");

        backgroundBluetoothMonitoringService();
        postApplicationBackgroundedEvent();
    }

    protected void backgroundBluetoothMonitoringService() {
        startMonitoringService(true);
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

    public boolean getAutoModeEnabledFlag() {
        return getBooleanPreference("AUTO_MODE_ENABLED_FLAG", getResources().getBoolean(R.bool.auto_mode_enabled_default));
    }

    public void setAutoModeEnabledFlag(final boolean autoModeEnabledFlag) {
        setPreference("AUTO_MODE_ENABLED_FLAG", autoModeEnabledFlag);
    }

    protected void startMonitoringService(final boolean shouldBackground) {

        // Don't even bother starting service if BT isn't running.. The main activity will try to convince user to
        // do otherwise, and if so, will start the service manually at that time.

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
            buttonDiscoveryServiceIntent.putExtra(MonitoringService.RUN_IN_BACKGROUND, shouldBackground);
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
}
