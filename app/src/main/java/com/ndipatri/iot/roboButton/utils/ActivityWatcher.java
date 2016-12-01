package com.ndipatri.iot.roboButton.utils;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

public class ActivityWatcher implements Application.ActivityLifecycleCallbacks {

    private static RoboLogger Log = new RoboLogger(ActivityWatcher.class);

    private int activitiesStarted = 0;
    private int activitiesStopped = 0;

    private ActivityWatcherCallbacks callbacks;

    public interface ActivityWatcherCallbacks {
        void onAnyActivityStarted();
        void onLastActivityStopped();
    }

    @Override
    public void onActivityStarted(Activity activity) {
        activitiesStarted++;
        Log.d("declaringLastActivityStarted!");
        callbacks.onAnyActivityStarted();
    }

    public void registerActivityWatcherCallbacks(ActivityWatcherCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    @Override
    public void onActivityStopped(Activity activity) {
        activitiesStopped++;

        if (activitiesStarted == activitiesStopped && !activity.isChangingConfigurations()) {
            Log.d("declaringLastActivityStopped!");
            activitiesStopped = 0;
            activitiesStarted = 0;
            callbacks.onLastActivityStopped();
        }
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }
    @Override
    public void onActivityResumed(Activity activity) {
    }
    @Override
    public void onActivityPaused(Activity activity) {
    }
    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }
    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}

