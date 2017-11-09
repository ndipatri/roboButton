package com.ndipatri.iot.roboButton.models


import android.content.Context

import com.google.common.primitives.Bytes
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.utils.RoboLogger

import org.apache.commons.codec.DecoderException
import org.apache.commons.codec.binary.Hex

import io.realm.RealmObject
import io.realm.annotations.PrimaryKey

class EddystoneBeacon (

        @PrimaryKey
        val hardwareAddress: String,

        var namespaceHex: String,

        var instanceHex: String,

        val context: Context

    ): RealmObject() {

    var description = context.getString(R.string.a_new_beacon)

    var batteryVoltage: Short? = null

    var temperatureInFahrenheit: Int? = null

    var distanceThreshold: Int = BEACON_MAX_RANGE_DEFAULT

    var isInRange = false
        private set

    // indicates that the 'inRange' values has been updated.  Meant as a flag
    // for processes watching for this state change.
    // aka 'dirty flag'
    var isRangeStateChanged = false

    var currentDistance: Int = BEACON_OUT_OF_RANGE_VALUE
        set(currentDistance) {
            field = currentDistance

            val oldInRange = this.isInRange
            this.isInRange = currentDistance <= distanceThreshold
            this.isRangeStateChanged = oldInRange != this.isInRange

            if (this.isRangeStateChanged) {
                Log.d("rangeStateChanged for Beacon (" + this + ").")
            }
        }


    var placeId: String? = null

    val advertiseId: ByteArray
        get() {

            var namespaceBytes = ByteArray(0)
            try {
                namespaceBytes = Hex.decodeHex(namespaceHex!!.toCharArray())
            } catch (e: DecoderException) {
                e.printStackTrace()
            }

            var instanceBytes = ByteArray(0)
            try {
                instanceBytes = Hex.decodeHex(instanceHex!!.toCharArray())
            } catch (e: DecoderException) {
                e.printStackTrace()
            }

            return Bytes.concat(namespaceBytes, instanceBytes)
        }

    override fun equals(o: Any?): Boolean {
        if (this === o) return true
        if (o == null || javaClass != o.javaClass) return false

        val that = o as EddystoneBeacon?

        return hardwareAddress == that!!.hardwareAddress
    }

    override fun hashCode(): Int {
        return hardwareAddress.hashCode()
    }

    override fun toString(): String {
        return "EddystoneBeacon{" +
                "hardwareAddress='" + hardwareAddress + '\'' +
                ", namespaceHex='" + namespaceHex + '\'' +
                ", instanceHex='" + instanceHex + '\'' +
                ", batteryVoltage=" + batteryVoltage +
                ", temperature=" + temperatureInFahrenheit +
                ", description='" + description + '\'' +
                ", currentDistance=" + this.currentDistance +
                ", inRange=" + isInRange +
                ", placeId=" + placeId +
                ", distanceThreshold ='" + distanceThreshold + '\'' +
                '}'
    }

    companion object {

        private val Log = RoboLogger(EddystoneBeacon::class.java)

        val BEACON_MAX_RANGE_DEFAULT = 5
        val BEACON_OUT_OF_RANGE_VALUE = 999
    }
}
