package com.ndipatri.iot.roboButton.utils;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;

public class ApplicationWatcher implements Application.ActivityLifecycleCallbacks {

    private static RoboLogger LOG = new RoboLogger(ApplicationWatcher.class);

    private int activitiesStarted = 0;
    private int activitiesStopped = 0;

    public enum APP_STATE {
        BACKGROUND,
        FOREGROUND;
    }

    private PublishSubject<APP_STATE> appStateSubject = PublishSubject.create();

    public ApplicationWatcher(Application application) {
        application.registerActivityLifecycleCallbacks(this);
    }

    public Observable<APP_STATE> getAppState() {
        return appStateSubject;
    }

    @Override
    public void onActivityStarted(Activity activity) {
        activitiesStarted++;
        LOG.d("App is foregrounded!");

        appStateSubject.onNext(APP_STATE.FOREGROUND);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        activitiesStopped++;

        if (activitiesStarted == activitiesStopped && !activity.isChangingConfigurations()) {
            activitiesStopped = 0;
            activitiesStarted = 0;

            LOG.d("App is backgrounded!");

            appStateSubject.onNext(APP_STATE.BACKGROUND);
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

