package com.ndipatri.iot.roboButton.models

import android.content.Context
import com.google.common.primitives.Bytes
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmObject
import io.realm.RealmResults
import io.realm.Sort
import io.realm.annotations.PrimaryKey
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.await
import org.apache.commons.codec.DecoderException
import org.apache.commons.codec.binary.Hex

open class EddystoneBeacon() : RealmObject() {

    // Will be populated by Realm during default construction.
    @PrimaryKey
    lateinit var hardwareAddress: String

    var namespaceHex: String? = null

    var instanceHex: String? = null

    var description: String? = null

    constructor(hardwareAddress: String, namespaceHex: String, instanceHex: String, context: Context) : this() {
        this.hardwareAddress = hardwareAddress
        this.namespaceHex = namespaceHex
        this.instanceHex = instanceHex

        this.description = context.getString(R.string.a_new_beacon)
    }

    // Default constructor only called by Realm

    var batteryVoltage: Short? = null

    var temperatureInFahrenheit: Int? = null

    var distanceThreshold: Int = BEACON_MAX_RANGE_DEFAULT

    var inRange = false
        private set

    // indicates that the 'inRange' values has been updated.  Meant as a flag
    // for processes watching for this state change.
    // aka 'dirty flag'
    var isRangeStateChanged = false

    var currentDistance: Int = BEACON_OUT_OF_RANGE_VALUE
        set(currentDistance) {
            field = currentDistance

            val oldInRange = this.inRange
            this.inRange = currentDistance <= distanceThreshold
            this.isRangeStateChanged = oldInRange != this.inRange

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

    // Default constructor only called by Realm
    override fun hashCode(): Int {
        return hardwareAddress!!.hashCode()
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
                ", inRange=" + inRange +
                ", placeId=" + placeId +
                ", distanceThreshold ='" + distanceThreshold + '\'' +
                '}'
    }

    companion object {

        private val Log = RoboLogger(EddystoneBeacon::class.java)

        val BEACON_MAX_RANGE_DEFAULT = 5
        val BEACON_OUT_OF_RANGE_VALUE = 999


        // It is assumed the passed beacon is a DTO (detached)
        fun extractBeaconMetaDataFromCloud(beacon: EddystoneBeacon) {
            Log.d("Found beacon! ($beacon')")

            // Some beacon information is stored in the Google Cloud so it's available to
            // all consumers of these beacons and is mutable.
            //
            // We could use Google's NearbyAPI, but it has requirements on the foregrounded-ness of
            // our app, so we use the ProximityAPI, particularly since we're already using it...
            //

            // We use the unauthorized version so the user isn't challenged in any way: the user's google account
            // doesn't have to be declared.

            // This is a fire-and-forget and can exist beyond the lifecycle of anything call it...
            GlobalScope.launch {

                try {
                    GoogleProximity.instance!!
                            .retrieveAttachment(beacon.advertiseId).await()

                            ?.let { beaconAttachment ->
                                Log.d("Information retrieved for found beacon: '$beaconAttachment'.")

                                val (description, distanceThreshold, placeId) = RoboBeaconAttachment(beaconAttachment)

                                beacon.description = description
                                beacon.distanceThreshold = distanceThreshold
                                beacon.placeId = placeId

                                updateBeacon(beacon)

                            } ?: let {
                                Log.d("No attachment exists for found beacon! Assuming default values.")

                                val (description, distanceThreshold, placeId) = RoboBeaconAttachment()

                                beacon.description = description
                                beacon.distanceThreshold = distanceThreshold
                                beacon.placeId = placeId

                                updateBeacon(beacon)
                            }
                } catch (e: Exception) {
                    Log.e("Error while retrieving attachment.", e)

                    updateBeacon(beacon)
                }
            }
        }

        fun updateBeacon(beacon: EddystoneBeacon) {
            Log.d("Updating beacon ($beacon).")

            val realm = Realm.getDefaultInstance()
            realm.executeTransactionAsync { realm1 ->

                var beaconUpdated = true
                val existingBeacon = EddystoneBeacon.getBeaconById(realm1, beacon.hardwareAddress!!)
                if (null != existingBeacon) {

                    if (existingBeacon.distanceThreshold == beacon.distanceThreshold &&
                            existingBeacon.namespaceHex == beacon.namespaceHex &&
                            existingBeacon.instanceHex == beacon.instanceHex &&
                            existingBeacon.description == beacon.description &&
                            existingBeacon.batteryVoltage == beacon.batteryVoltage &&
                            existingBeacon.temperatureInFahrenheit == beacon.temperatureInFahrenheit &&
                            existingBeacon.currentDistance == beacon.currentDistance &&
                            existingBeacon.placeId == beacon.placeId) {

                        beaconUpdated = false
                    }
                }

                if (beaconUpdated) {
                    Log.d("Detected beacon update.")
                    realm1.copyToRealmOrUpdate(beacon)
                } else {
                    Log.d("Ignoring redundant beacon update.")
                }
            }
            realm.close()
        }

        // It is assumed the passed Realm will be closed properly elsewhere.
        fun getBeaconById(realm: Realm, hardwareAddress: String): EddystoneBeacon? {
            return realm.where(EddystoneBeacon::class.java)
                    .equalTo("hardwareAddress", hardwareAddress)
                    .findFirst()
        }

        // It is assumed the passed Realm will be closed properly elsewhere.
        fun getAllBeacons(realm: Realm): RealmResults<EddystoneBeacon> {
            return realm.where(EddystoneBeacon::class.java).findAll()
        }

        // It is assumed the passed Realm will be closed properly elsewhere.
        fun getClosestBeacon(realm: Realm): EddystoneBeacon? {
            return realm.where(EddystoneBeacon::class.java)
                    .equalTo("inRange", true)
                    .findAll()
                    .sort("currentDistance", Sort.ASCENDING)
                    .first(null)
        }

        // It is assumed the passed Realm will be closed properly elsewhere.
        fun getNearbyBeacons(realm: Realm): RealmResults<EddystoneBeacon> {
            return realm.where(EddystoneBeacon::class.java)
                    .equalTo("inRange", true)
                    .findAll()
        }

        fun getGeoLocatedBeacons(realm: Realm): RealmResults<EddystoneBeacon> {
            return realm.where(EddystoneBeacon::class.java)
                    .isNotNull("placeId")
                    .findAll()
        }

        fun getAllBeaconsOrderedByDistance(realm: Realm): RealmResults<EddystoneBeacon> {
            return realm.where(EddystoneBeacon::class.java)
                    .lessThan("currentDistance", EddystoneBeacon.BEACON_OUT_OF_RANGE_VALUE)
                    .findAll()
                    .sort("currentDistance", Sort.ASCENDING)
        }

        fun declareAllLost() {
            val realm = Realm.getDefaultInstance()
            realm.executeTransactionAsync { realm1 ->
                val beacons = realm1.where(EddystoneBeacon::class.java).findAll()
                for (beacon in beacons) {
                    beacon.currentDistance = EddystoneBeacon.BEACON_OUT_OF_RANGE_VALUE
                }
                realm1.copyToRealmOrUpdate(beacons)
            }
            realm.close()
        }
    }
}
