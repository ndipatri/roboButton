package com.ndipatri.iot.roboButton.utils;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.disposables.Disposable;

public class ApplicationWatcher implements Application.ActivityLifecycleCallbacks {

    private static RoboLogger LOG = new RoboLogger(ApplicationWatcher.class);

    private int activitiesStarted = 0;
    private int activitiesStopped = 0;

    public enum APP_STATE {
        BACKGROUND,
        FOREGROUND;
    }

    private List<ObservableEmitter<APP_STATE>> applicationBackgrouondStateSubscribers = new ArrayList<>();

    public ApplicationWatcher(Application application) {
        application.registerActivityLifecycleCallbacks(this);
    }

    public Observable<APP_STATE> getAppState() {
        return Observable.create(new ObservableOnSubscribe<APP_STATE>() {
            @Override
            public void subscribe(ObservableEmitter<APP_STATE> observableEmitter) throws Exception {
                LOG.d("Added appState subscriber.");
                applicationBackgrouondStateSubscribers.add(observableEmitter);

                observableEmitter.setDisposable(new Disposable() {
                    @Override
                    public void dispose() {
                        LOG.d("Removed appState subscriber.");
                        applicationBackgrouondStateSubscribers.remove(observableEmitter);
                    }

                    @Override
                    public boolean isDisposed() {
                        return applicationBackgrouondStateSubscribers.contains(observableEmitter);
                    }
                });
            }
        });
    }

    @Override
    public void onActivityStarted(Activity activity) {
        activitiesStarted++;
        LOG.d("App is foregrounded!");

        for (ObservableEmitter<APP_STATE> emitter : applicationBackgrouondStateSubscribers) {
            emitter.onNext(APP_STATE.FOREGROUND);
        }
    }

    @Override
    public void onActivityStopped(Activity activity) {
        activitiesStopped++;

        if (activitiesStarted == activitiesStopped && !activity.isChangingConfigurations()) {
            activitiesStopped = 0;
            activitiesStarted = 0;

            LOG.d("App is backgrounded!");

            for (ObservableEmitter<APP_STATE> emitter : applicationBackgrouondStateSubscribers) {
                emitter.onNext(APP_STATE.BACKGROUND);
            }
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

