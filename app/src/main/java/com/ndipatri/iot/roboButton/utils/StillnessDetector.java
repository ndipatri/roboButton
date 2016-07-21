package com.ndipatri.iot.roboButton.utils;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;

import com.ndipatri.iot.roboButton.events.UserActivityEvent;

import java.util.ArrayList;
import java.util.List;

public class StillnessDetector {

    private static RoboLogger Log = new RoboLogger(StillnessDetector.class);

    private BusProvider bus;

    private SensorManager sensorManager;
    private Sensor motionSensor;

    // This is how many sensorChange readings we get back from the Sensor object
    // before we exract an average sample... the mean population size
    private static final int CHANGES_PER_SAMPLE = 60;

    // This is how many samples we collect in a cycle.
    private static final int SAMPLES_PER_CYCLE = 20;

    // This is how long we sleep in between cycles.
    private static final int CYCLE_QUIET_INTERVAL_SECONDS = 10;

    // These are the change thresholds that are used when comparing adjacent
    // samples to determine motino.
    private static final float deltaThresholdX = .30f;
    private static final float deltaThresholdY = .30f;
    private static final float deltaThresholdZ = .30f;

    boolean inMotion = false;
    int sampleCount = 0;
    Position previousAverage = null;

    public StillnessDetector(BusProvider bus, Context context) {
        this.bus = bus;

        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);

        startMotionSensor();
    }

    public boolean inMotion() {
        return inMotion;
    }

    private SlidingAverage slidingAverage = new SlidingAverage(CHANGES_PER_SAMPLE, new AverageListener() {
        @Override
        public void sampleAcquired(Position currentAverage) {
            if (null == previousAverage) {
                previousAverage = currentAverage;
                return;
            }

            float motionChangeX = Math.abs(previousAverage.x - currentAverage.x)/Math.abs(previousAverage.x);
            float motionChangeY = Math.abs(previousAverage.y - currentAverage.y)/Math.abs(previousAverage.y);
            float motionChangeZ = Math.abs(previousAverage.z - currentAverage.z)/Math.abs(previousAverage.z);

            Log.d(String.format("Motion changeX=%f, changeY=%f, changeZ=%f, inMotion=%b",
                    motionChangeX,
                    motionChangeY,
                    motionChangeZ,
                    inMotion));

            boolean needNotification;
            if (motionChangeX > deltaThresholdX ||
                motionChangeY > deltaThresholdY ||
                motionChangeZ > deltaThresholdZ) {

                Log.d("Motion detected!");

                needNotification = !inMotion;

                inMotion = true;
            } else {
                needNotification = inMotion;

                inMotion = false;
            }

            previousAverage = currentAverage;

            sampleCount++;
            if (sampleCount > SAMPLES_PER_CYCLE) {
                sampleCount = 0;
                previousAverage = null;
                stopMotionSensor();
                new Handler().postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        startMotionSensor();
                    }
                }, CYCLE_QUIET_INTERVAL_SECONDS*1000);
            }

            if (needNotification) {
                bus.post(new UserActivityEvent());
            }
        }
    });

    private SensorEventListener sensorEventListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent sensorEvent) {
            float[] values = sensorEvent.values;
            slidingAverage.addValue(new Position(values[0], values[1], values[2]));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int i) {}
    };

    protected void startMotionSensor() {
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        sensorManager.registerListener(sensorEventListener, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    protected void stopMotionSensor() {
        sensorManager.unregisterListener(sensorEventListener);
    }

    public interface AverageListener {
        void sampleAcquired(Position averagePosition);
    }

    private class Position {

        public Position(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        float x;
        float y;
        float z;
    }

    private class SlidingAverage {
        AverageListener listener;
        List<Float> valuesX = new ArrayList<>();
        List<Float> valuesY = new ArrayList<>();
        List<Float> valuesZ = new ArrayList<>();
        int size;
        int count = 0;

        public SlidingAverage(int size, AverageListener listener) {
            this.size = size;
            this.listener = listener;
        }

        public void addValue(Position position) {
            valuesX.add(0, position.x);
            valuesY.add(0, position.y);
            valuesZ.add(0, position.z);
            if (valuesX.size() > size) {
                valuesX.remove(size);
                valuesY.remove(size);
                valuesZ.remove(size);
            }
            count++;

            if (count == size) {
                listener.sampleAcquired(new Position(getAverage(valuesX),
                        getAverage(valuesY),
                        getAverage(valuesZ)));
                count = 0;
            }
        }

        public float getAverage(List<Float> values) {
            float sum = 0f;
            for (Float value : values) {
                sum += value;
            }

            return sum/size;
        }
    }
}
