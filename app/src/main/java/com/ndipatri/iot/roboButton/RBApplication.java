package com.ndipatri.iot.roboButton;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

import com.facebook.stetho.Stetho;
import com.google.api.client.repackaged.com.google.common.base.Strings;
import com.ndipatri.iot.roboButton.dagger.ObjectGraph;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.ProximalContextModeChange;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.ActivityWatcher;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.stillness.StillnessDetector;

import javax.inject.Inject;

public class RBApplication extends Application {

    private static RoboLogger Log = new RoboLogger(RBApplication.class);

    public static final String APPLICATION_PREFS = "RoboButton.prefs";

    // This is useful for knowing when to send/clear-out notifications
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

        notificationHelper.clearAllNotifications();
        bus.post(new ApplicationFocusChangeEvent());
    }

    protected void onBackground() {
        Log.d("Application backgrounded...");

        bus.post(new ApplicationFocusChangeEvent());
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

    public void setStillnessTuning_PopulationSize(final int populationSize) {
        setPreference("STILLNESS_TUNING_POPULATION_SIZE", populationSize);
    }
    public int getStillnessTuning_PopulationSize() {
        return getIntegerPreference("STILLNESS_TUNING_POPULATION_SIZE", StillnessDetector.STILLNESS_TUNING_POPULATION_SIZE_DEFAULT);
    }

    public void setStillnessTuning_SamplesPerCycle(final int samplesPerCycle) {
        setPreference("STILLNESS_TUNING_SAMPLES_PER_CYCLE", samplesPerCycle);
    }
    public int getStillnessTuning_SamplesPerCycle() {
        return getIntegerPreference("STILLNESS_TUNING_SAMPLES_PER_CYCLE", StillnessDetector.STILLNESS_SAMPLES_PER_CYCLE_DEFAULT);
    }

    public void setStillnessTuning_QuietInterval(final int quietInterval) {
        setPreference("STILLNESS_TUNING_QUIET_INTERVAL", quietInterval);
    }
    public int getStillnessTuning_QuietInterval() {
        return getIntegerPreference("STILLNESS_TUNING_QUIET_INTERVAL", StillnessDetector.STILLNESS_QUIET_INTERVAL_SECONDS_DEFAULT);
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

    public boolean getAutoModeEnabled() {
        return getBooleanPreference("AUTO_MODE_ENABLED_FLAG", getResources().getBoolean(R.bool.auto_mode_enabled_default));
    }

    public void setAutoModeEnabled(final boolean autoModeEnabledFlag) {
        setPreference("AUTO_MODE_ENABLED_FLAG", autoModeEnabledFlag);
    }

    public boolean getProximalContextEnabled() {
        return getBooleanPreference("PROXIMAL_CONTEXT_ENABLED_FLAG", getResources().getBoolean(R.bool.proximal_context_enabled_default));
    }

    public void setProximalContextEnabled(final boolean proximalContextEnabledFlag) {
        setPreference("PROXIMAL_CONTEXT_ENABLED_FLAG", proximalContextEnabledFlag);

        startService(new Intent(this, SystemStateService.class));

        bus.post(new ProximalContextModeChange());
    }

    public boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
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
