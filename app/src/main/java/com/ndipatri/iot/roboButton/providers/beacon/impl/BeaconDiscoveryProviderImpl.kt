package com.ndipatri.iot.roboButton.providers.beacon.impl

import android.content.Context
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.googleproximity.utils.BeaconScanHelper
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.reactivex.Observer
import io.reactivex.disposables.Disposable
import io.realm.Realm
import org.altbeacon.beacon.Beacon

class BeaconDiscoveryProviderImpl(private val context: Context) : BeaconDiscoveryProvider() {

    override var isScanning: Boolean = false
        private set

    private var nearbyBeaconDisposable: Disposable? = null

    init {
        RBApplication.instance.graph.inject(this)
    }

    override fun onStartBeaconDiscovery() {
        Log.d("Starting beacon discovery...")

        // A beacon with this namespace is, by definition, a roboButton beacon
        val beaconNamespaceId = context.resources.getString(R.string.beaconNamespaceId)

        GoogleProximity.getInstance().scanForNearbyBeacon(beaconNamespaceId).subscribe(object : Observer<BeaconScanHelper.BeaconUpdate> {
            override fun onSubscribe(nearbyBeaconDisposable: Disposable) {
                Log.d("subscribed.")
                this@BeaconDiscoveryProviderImpl.nearbyBeaconDisposable = nearbyBeaconDisposable
            }

            override fun onNext(nearbyBeaconUpdate: BeaconScanHelper.BeaconUpdate) {
                val nearbyBeaconOptional = nearbyBeaconUpdate.beacon

                if (nearbyBeaconOptional.isPresent) {
                    Log.d("Nearby beacon found!")
                    processNearbyBeacon(nearbyBeaconOptional.get())
                } else {
                    Log.d("No more nearby beacons!")
                    EddystoneBeacon.declareAllLost()
                }
            }

            override fun onError(e: Throwable) {
                Log.e("Error looking for nearby beacons!", e)
                onStopBeaconDiscovery()
            }

            override fun onComplete() {
                Log.d("Stopped scanning!")
                onStopBeaconDiscovery()
            }
        })

        isScanning = true
    }

    override fun onStopBeaconDiscovery() {
        Log.d("Stopping AltBeacon discovery...")

        nearbyBeaconDisposable?.dispose()
        GoogleProximity.getInstance().stopBeaconScanning()

        isScanning = false
    }

    private fun processNearbyBeacon(nearbyBeacon: Beacon) {
        // UID Frame
        if (nearbyBeacon.serviceUuid == 0xfeaa && nearbyBeacon.beaconTypeCode == 0x00) {

            val realm = Realm.getDefaultInstance()
            try {

                val namespaceId = nearbyBeacon.id1
                val namespaceIdHex = namespaceId.toHexString().substring(2)

                val instanceId = nearbyBeacon.id2
                val instanceIdHex = instanceId.toHexString().substring(2)

                val detachedEddystoneBeacon: EddystoneBeacon

                val eddystoneBeacon = EddystoneBeacon.getBeaconById(realm, nearbyBeacon.bluetoothAddress)
                if (null != eddystoneBeacon) {
                    detachedEddystoneBeacon = realm.copyFromRealm(eddystoneBeacon)

                    // this might have changed
                    detachedEddystoneBeacon.namespaceHex = namespaceIdHex
                    detachedEddystoneBeacon.instanceHex = instanceIdHex
                } else {
                    detachedEddystoneBeacon = EddystoneBeacon(nearbyBeacon.bluetoothAddress,
                                                              namespaceIdHex,
                                                              instanceIdHex,
                                                              context)
                }

                val currentDistance = nearbyBeacon.distance.toInt()
                detachedEddystoneBeacon.currentDistance = currentDistance
                Log.d("EddystoneBeacon detected at distance '" + currentDistance + "', (" + detachedEddystoneBeacon + "), (rssi='" + nearbyBeacon.rssi + "')!")

                // Do we have telemetry data?
                if (nearbyBeacon.extraDataFields.size > 0) {
                    val batteryMilliVolts = nearbyBeacon.extraDataFields[1]
                    detachedEddystoneBeacon.batteryVoltage = batteryMilliVolts.toShort()

                    val tempFahenheit = (nearbyBeacon.extraDataFields[2] / 100).toInt()
                    detachedEddystoneBeacon.temperatureInFahrenheit = tempFahenheit
                }

                EddystoneBeacon.extractBeaconMetaDataFromCloud(detachedEddystoneBeacon)
            } finally {
                realm.close()
            }
        }
    }

    companion object {
        private val Log = RoboLogger(BeaconDiscoveryProviderImpl::class.java)
    }
}
