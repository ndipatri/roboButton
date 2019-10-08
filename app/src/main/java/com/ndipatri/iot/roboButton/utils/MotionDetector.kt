package com.ndipatri.iot.roboButton.utils

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

import io.reactivex.Observable
import kotlinx.coroutines.channels.BroadcastChannel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.rx2.asFlowable

class MotionDetector(protected val context: Context) {

    private val sensorManager: SensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private var motionSensor: Sensor? = null

    private val motionChannel = BroadcastChannel<Acceleration>(1)

    // Last emitted value.
    var inMotion: Boolean = false

    // Total sensor samples memory size
    private val POPULATION_SIZE = 200

    fun startMotionSensor() {
        LOG.d("Starting ...")

        if (null == motionSensor) {
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

            sensorManager.registerListener(motionSensorListener, motionSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stopMotionSensor() {
        LOG.d("Stopping ...")

        if (null != motionSensor) {
            sensorManager.unregisterListener(motionSensorListener, motionSensor)
            motionSensor = null
        }
    }

    private val motionSensorListener: SensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(sensorEvent: SensorEvent) {
            motionSubject.onNext(Acceleration(sensorEvent.values[0],
                    sensorEvent.values[1],
                    sensorEvent.values[2]))
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
    }

    // every two acceleration values
    // we transform these into a boolean samples.. 'true' if the two acceleration
    // values differ enough to be considered velocity...
    // every POPULATION_SIZE*.80, collect POPULATION_SIZE samples
    // now process this population
    // average
    // only emit if change from previous value
    // only emit if change from previous value
    val inMotionEvents: Flow<Boolean>
        get() = motionChannel.asFlow()
                .segment(2)
                .map {
                   it[0].inMotion(it[1])
                }




//    val inMotionEvents: Observable<Boolean>
//        get() = motionSubject
//                .buffer(2)
//                .flatMap { accelerationPair -> Observable.just(accelerationPair[0].inMotion(accelerationPair[1])) }
//                .buffer(POPULATION_SIZE, (POPULATION_SIZE * .80).toInt())
//                .flatMap { inMotionList ->
//                    var sum = 0
//                    for (inMotion in inMotionList) {
//                        sum += if (inMotion) +1 else -1
//                    }
//
//                    inMotion = sum >= 0
//                    LOG.d("inMotion (" + inMotion + ") after '" + inMotionList.size + "' samples.")
//
//                    Observable.just(inMotion)
//                }
//                .distinctUntilChanged()

    private inner class Acceleration(internal var x: Float, internal var y: Float, internal var z: Float) {

        /**
         * @param other
         * @return Returns true if the change between these two accelerations
         * (a.k.a first derivative, velocity) represents a change in position (aka motion)
         */
        fun inMotion(other: Acceleration): Boolean {
            val motionChangeX = Math.abs(other.x - x) / Math.abs(other.x)
            val motionChangeY = Math.abs(other.y - y) / Math.abs(other.y)
            val motionChangeZ = Math.abs(other.z - z) / Math.abs(other.z)

            // this seemed too sensitive.
            //boolean inMotion = motionChangeX > .20f || motionChangeY > .20f || motionChangeZ > .20f;

            //LOG.d("inMotion raw values (x=" + motionChangeX + "),y=" + motionChangeY + ",z=" + motionChangeZ + ")");

            return motionChangeX > .5f || motionChangeY > .5f || motionChangeZ > .5f
        }
    }

    companion object {

        private val LOG = RoboLogger(MotionDetector::class.java)
    }
}
