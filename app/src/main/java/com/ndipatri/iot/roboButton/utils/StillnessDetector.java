package com.ndipatri.iot.roboButton.utils;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import com.ndipatri.iot.roboButton.fragments.BeaconStatusFragment;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.Observer;
import io.reactivex.disposables.Disposable;

public class StillnessDetector {

    private static RoboLogger LOG = new RoboLogger(StillnessDetector.class);

    private SensorManager sensorManager;
    private Sensor motionSensor;

    // Total sensor samples memory size
    private int populationSize = 200;

    private List<ObservableEmitter<Acceleration>> accelerationSubscribers = new ArrayList<>();
    private Observable<Acceleration> accelerationObservable;

    // Last emitted value.
    private boolean inMotion;

    public StillnessDetector(Context context) {
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);

        accelerationObservable = Observable.create(new ObservableOnSubscribe<Acceleration>() {
            @Override
            public void subscribe(ObservableEmitter<Acceleration> accelerationSubscriber) throws Exception {
                LOG.d("Added motion subscriber.");
                accelerationSubscribers.add(accelerationSubscriber);

                accelerationSubscriber.setDisposable(new Disposable() {
                    @Override
                    public void dispose() {
                        LOG.d("Removed motion subscriber.");
                        accelerationSubscribers.remove(accelerationSubscriber);
                    }

                    @Override
                    public boolean isDisposed() {
                        return accelerationSubscribers.contains(accelerationSubscriber);
                    }
                });
            }
        });

        startMotionSensor();
    }

    private void startMotionSensor() {
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        sensorManager.registerListener(new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent sensorEvent) {
                for (ObservableEmitter<Acceleration> accelerationSubscriber : accelerationSubscribers) {
                    accelerationSubscriber.onNext(new Acceleration(sensorEvent.values[0],
                                                                   sensorEvent.values[1],
                                                                   sensorEvent.values[2]));
                }
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {}
        }, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    public Observable<Boolean> getInMotionEvents() {

        return accelerationObservable
                // every two acceleration values
                .buffer(2)

                // we transform these into a boolean samples.. 'true' if the two acceleration
                // values differ enough to be considered velocity...
                .flatMap(accelerationPair -> Observable.just(accelerationPair.get(0).inMotion(accelerationPair.get(1))))

                // every populationSize*.80, collection populationSize samples
                .buffer(populationSize, (int) (populationSize * .80))

                // now process this population
                .flatMap(inMotionList -> {

                    // average
                    int sum = 0;
                    for (boolean inMotion : inMotionList) {
                        sum += (inMotion ? +1 : -1);
                    }

                    inMotion = sum >= 0;
                    LOG.d("inMotion (" + inMotion + ") after '" + inMotionList.size() + "' samples.");

                    return Observable.just(inMotion);
                })

                // only emit if change from previous value
                .distinctUntilChanged();
    }

    public boolean inMotion() {
        return inMotion;
    }

    private class Acceleration {

        public Acceleration(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        float x;
        float y;
        float z;

        /**
         * @param other
         * @return Returns true if the change between these two accelerations
         * (a.k.a first derivative, velocity) represents a change in position (aka motion)
         */
        public boolean inMotion(Acceleration other) {
            float motionChangeX = Math.abs(other.x - x) / Math.abs(other.x);
            float motionChangeY = Math.abs(other.y - y) / Math.abs(other.y);
            float motionChangeZ = Math.abs(other.z - z) / Math.abs(other.z);

            return motionChangeX > .20f || motionChangeY > .20f || motionChangeZ > .20f;
        }
    }
}
