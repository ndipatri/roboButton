package com.ndipatri.iot.roboButton.utils;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;

public class MotionDetector {

    private static RoboLogger LOG = new RoboLogger(MotionDetector.class);

    private SensorManager sensorManager;
    private Sensor motionSensor;

    // Total sensor samples memory size
    private int populationSize = 200;

    private final Subject<Acceleration> motionSubject = PublishSubject.create();

    // Last emitted value.
    private boolean inMotion;

    protected Context context;

    public MotionDetector(Context context) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.context = context;
    }

    protected SensorEventListener motionSensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent sensorEvent) {
            motionSubject.onNext(new Acceleration(sensorEvent.values[0],
                    sensorEvent.values[1],
                    sensorEvent.values[2]));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    public void startMotionSensor() {
        LOG.d("Starting ...");

        if (null == motionSensor) {
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

            sensorManager.registerListener(motionSensorListener, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    public void stopMotionSensor() {
        LOG.d("Stopping ...");

        if (null != motionSensor) {
            sensorManager.unregisterListener(motionSensorListener, motionSensor);
            motionSensor = null;
        }
    }

    public Observable<Boolean> getInMotionEvents() {

        return motionSubject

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

            // this seemed too sensitive.
            //boolean inMotion = motionChangeX > .20f || motionChangeY > .20f || motionChangeZ > .20f;

            boolean inMotion = motionChangeX > .5f || motionChangeY > .5f || motionChangeZ > .5f;

            //LOG.d("inMotion raw values (x=" + motionChangeX + "),y=" + motionChangeY + ",z=" + motionChangeZ + ")");

            return inMotion;
        }
    }
}
