package com.ndipatri.iot.roboButton.utils.stillness;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.events.ProximalContextModeChange;
import com.ndipatri.iot.roboButton.events.StillnessSettingsChangedEvent;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import java.util.ArrayList;
import java.util.List;

public class StillnessDetector {

    private static RoboLogger Log = new RoboLogger(StillnessDetector.class);

    public static final int STILLNESS_TUNING_POPULATION_SIZE_DEFAULT = 100;
    public static final int STILLNESS_SAMPLES_PER_CYCLE_DEFAULT = 60;
    public static final int STILLNESS_QUIET_INTERVAL_SECONDS_DEFAULT = 20;

    private BusProvider bus;

    private SensorManager sensorManager;
    private Sensor motionSensor;

    // This is how many sensorChange readings we get back from the Sensor object
    // before we extract an average sample... the mean population size
    private int populationSize;

    // This is how many samples we collect in a cycle.
    private int samplesPerCycle;

    // This is how long we sleep in between cycles.
    private int quietIntervalSeconds;

    // These are the change thresholds that are used when comparing adjacent
    // samples to determine motino.
    private static final float deltaThresholdX = .20f;
    private static final float deltaThresholdY = .20f;
    private static final float deltaThresholdZ = .20f;

    boolean inMotion = false;
    int sampleCount = 0;
    Position previousAverage = null;

    private Handler handler;

    private SlidingAverage slidingAverage;

    public StillnessDetector(BusProvider bus, Context context) {
        this.bus = bus;
        this.handler = new Handler();

        this.bus.register(this);

        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);

        restartMotionSensor();
    }

    protected void restartMotionSensor() {
        stopMotionSensor();
        loadStillnessSettings();
        startMotionSensor();
    }

    private void loadStillnessSettings() {
        populationSize = RBApplication.getInstance().getStillnessTuning_PopulationSize();
        samplesPerCycle = RBApplication.getInstance().getStillnessTuning_SamplesPerCycle();
        quietIntervalSeconds = RBApplication.getInstance().getStillnessTuning_QuietInterval();
    }

    public boolean inMotion() {
        return inMotion;
    }

    private SensorEventListener sensorEventListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent sensorEvent) {
            float[] values = sensorEvent.values;
            slidingAverage.addValue(new Position(values[0], values[1], values[2]));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int i) {}
    };

    public void startMotionSensor() {
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        sensorManager.registerListener(sensorEventListener, motionSensor, SensorManager.SENSOR_DELAY_NORMAL);

        slidingAverage = new SlidingAverage(populationSize, new AverageListener() {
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
                if (sampleCount > samplesPerCycle) {
                    Log.d("Finishing cycle...");
                    sampleCount = 0;
                    previousAverage = null;
                    stopMotionSensor();
                    new Handler().postDelayed(restartMotionSensorRunnable, quietIntervalSeconds*1000);
                }

                if (needNotification) {
                    bus.post(new UserActivityEvent());
                }
            }
        });
    }

    protected Runnable restartMotionSensorRunnable = new Runnable() {
        @Override
        public void run() {
            restartMotionSensor();
        }
    };

    public void stopMotionSensor() {
        sensorManager.unregisterListener(sensorEventListener);
        handler.removeCallbacks(restartMotionSensorRunnable);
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
                Log.d("Sample acquired...");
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

    @Subscribe
    public void onStillnessSettingsChanged(StillnessSettingsChangedEvent event) {
        restartMotionSensor();
    }

    @Subscribe
    public void onProximalContextModeChange(ProximalContextModeChange proximalContextModeChange) {
        if (RBApplication.getInstance().getProximalContextEnabled())     {
            restartMotionSensor();
        } else {
            stopMotionSensor();
        }
    }
}
