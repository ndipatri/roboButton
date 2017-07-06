package com.ndipatri.iot.roboButton;

import android.app.Application;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import android.preference.PreferenceManager;
import android.util.Log;

import com.f2prateek.rx.preferences2.Preference;
import com.f2prateek.rx.preferences2.RxSharedPreferences;
import com.google.api.client.repackaged.com.google.common.base.Strings;
import com.ndipatri.iot.googleproximity.container.GoogleProximity;
import com.ndipatri.iot.roboButton.dagger.ObjectGraph;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import io.realm.Realm;
import io.realm.RealmConfiguration;

public class RBApplication extends Application {

    public static final String AUTHORITY= BuildConfig.APPLICATION_ID+".provider";

    private static RoboLogger Log = new RoboLogger(RBApplication.class);

    private ApplicationWatcher.APP_STATE appState = ApplicationWatcher.APP_STATE.BACKGROUND;

    private ObjectGraph graph;

    private static RBApplication instance = null;

    public RBApplication() {
        instance = this;
    }

    private RxSharedPreferences sharedPreferences;

    @Inject
    protected ApplicationWatcher applicationWatcher;

    @Override
    public void onCreate() {
        super.onCreate();

        getGraph().inject(this);

        Realm.init(this);
        RealmConfiguration config = new RealmConfiguration
                .Builder()
                .deleteRealmIfMigrationNeeded()
                .build();

        sharedPreferences = RxSharedPreferences.create(PreferenceManager.getDefaultSharedPreferences(this));

        applicationWatcher.getAppState().subscribe(appState -> {
            Log.d("Application state updated (" + appState + ").");
            RBApplication.this.appState = appState;
        });

        GoogleProximity.initialize(this, isFlavorTypeWithSSLProxy());
    }

    public boolean isInBackground() {
        return appState == ApplicationWatcher.APP_STATE.BACKGROUND;
    }

    public synchronized ObjectGraph getGraph() {
        if (graph == null) {
            graph = ObjectGraph.Initializer.init(this);
        }

        return graph;
    }

    public static RBApplication getInstance() {
        return instance;
    }

    public void setGoogleAccountForOAuth(final String googleAccount) {
        getGoogleAccountForOAuth().set(googleAccount);
    }

    public void clearGoogleAccountForOAuth() {
        setGoogleAccountForOAuth(null);
    }

    public Preference<String> getGoogleAccountForOAuth() {
        return sharedPreferences.getString("GOOGLE_ACCOUNT_FOR_OAUTH", null);
    }

    public boolean hasGoogleAccountForOAuth() {
        return !Strings.isNullOrEmpty(getGoogleAccountForOAuth().get());
    }

    public boolean isAutoModeEnabled() {
        //noinspection ConstantConditions
        // default value guaranteed
        return getAutoModeEnabled().get();
    }

    public Preference<Boolean> getAutoModeEnabled() {
        return sharedPreferences.getBoolean("AUTO_MODE_ENABLED_FLAG", getResources().getBoolean(R.bool.auto_mode_enabled_default));
    }

    public void setAutoModeEnabled(final boolean autoModeEnabledFlag) {
        getAutoModeEnabled().set(autoModeEnabledFlag);
    }

    public boolean isProximalContextEnabled() {
        //noinspection ConstantConditions
        // default value guaranteed
        return getProximalContextEnabled().get();
    }

    public Preference<Boolean> getProximalContextEnabled() {
        return sharedPreferences.getBoolean("PROXIMAL_CONTEXT_ENABLED_FLAG", getResources().getBoolean(R.bool.proximal_context_enabled_default));
    }

    public void setProximalContextEnabled(final boolean proximalContextEnabledFlag) {
        getProximalContextEnabled().set(proximalContextEnabledFlag);
    }

    public boolean isScreenOn() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && powerManager.isInteractive() || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH && powerManager.isScreenOn();
    }

    public static final String FLAVOR_PREFIX_WITH_SSL_PROXY = "WithSSLProxy";

    public static boolean isFlavorTypeWithSSLProxy() {
        return BuildConfig.FLAVOR.contains(FLAVOR_PREFIX_WITH_SSL_PROXY);
    }
}
