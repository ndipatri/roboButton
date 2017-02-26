package com.ndipatri.iot.roboButton.utils;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.events.ProximalContextModeChange;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.squareup.otto.Subscribe;

import java.util.ArrayList;
import java.util.List;

public class StillnessDetector {

    private static RoboLogger Log = new RoboLogger(StillnessDetector.class);

    private BusProvider bus;

    private SensorManager sensorManager;
    private Sensor motionSensor;

    // Total sensor samples memory size
    private int populationSize = 200;

    // How many samples results in a reading
    private int sampleSize = 50;

    // This is how long we sleep in between cycles.
    private int quietIntervalSeconds = 10;

    // These are the change thresholds that are used when comparing adjacent
    // samples to determine motino.
    private static final float deltaThresholdX = .20f;
    private static final float deltaThresholdY = .20f;
    private static final float deltaThresholdZ = .20f;

    private List<Boolean> values = new ArrayList<>();

    private Position previousPosition = null;

    private int sampleCount = 0;

    private Handler handler;

    public StillnessDetector(BusProvider bus, Context context) {
        this.bus = bus;
        this.handler = new Handler();

        this.bus.register(this);

        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);

        startMotionSensor();
    }

    public boolean inMotion() {
        return getAverage(values);
    }

    private SensorEventListener sensorEventListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent sensorEvent) {

            Position currentPosition = new Position(sensorEvent.values[0], sensorEvent.values[1], sensorEvent.values[2]);
            sampleCount++;

            if (null == previousPosition) {
                previousPosition = currentPosition;
                return;
            }

            float motionChangeX = Math.abs(previousPosition.x - currentPosition.x)/Math.abs(previousPosition.x);
            float motionChangeY = Math.abs(previousPosition.y - currentPosition.y)/Math.abs(previousPosition.y);
            float motionChangeZ = Math.abs(previousPosition.z - currentPosition.z)/Math.abs(previousPosition.z);

            boolean inMotion = false;
            if (motionChangeX > deltaThresholdX ||
                motionChangeY > deltaThresholdY ||
                motionChangeZ > deltaThresholdZ) {

                inMotion = true;
            }

            values.add(0, inMotion);

            if (values.size() > populationSize) {
                values.remove(values.size()-1);
            }

            if (sampleCount == sampleSize) {
                Log.d("Sample acquired...");
                Log.d(String.format("Motion changeX=%f, changeY=%f, changeZ=%f, inMotion=%b",
                        motionChangeX,
                        motionChangeY,
                        motionChangeZ,
                        inMotion));

                bus.post(new UserActivityEvent());

                stopMotionSensor();
                new Handler().postDelayed(restartMotionSensorRunnable, quietIntervalSeconds*1000);
                sampleCount = 0;
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int i) {}
    };

    public void startMotionSensor() {
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        sensorManager.registerListener(sensorEventListener, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    protected Runnable restartMotionSensorRunnable = () -> startMotionSensor();

    public void stopMotionSensor() {
        sensorManager.unregisterListener(sensorEventListener);
        handler.removeCallbacks(restartMotionSensorRunnable);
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

    public boolean getAverage(List<Boolean> values) {
        int sum = 0;
        for (boolean value : values) {
            sum += (value ? +1 : -1);
        }

        return sum >= 0;
    }

    @Subscribe
    public void onProximalContextModeChange(ProximalContextModeChange proximalContextModeChange) {
        if (RBApplication.getInstance().isProximalContextEnabled())     {
            stopMotionSensor();
            startMotionSensor();
        } else {
            stopMotionSensor();
        }
    }
}
