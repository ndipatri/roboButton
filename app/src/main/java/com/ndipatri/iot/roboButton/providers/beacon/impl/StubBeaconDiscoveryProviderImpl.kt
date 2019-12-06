package com.ndipatri.iot.roboButton.providers.beacon.impl

import android.content.Context
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import org.altbeacon.beacon.Identifier
import java.util.*

class StubBeaconDiscoveryProviderImpl(val context: Context) : BeaconDiscoveryProvider() {

    private var timer :Timer? = null

    override var isScanning = false
        private set

    // fast in and out of range.
    //private var distanceList: List<Int> = listOf(2,4,5,6,6,6,5,4,2)

    // slow in and out of range
    private var distanceList: List<Int> = listOf(2,2,2,2,4,4,4,4,5,6,6,6,6,6,6,6,6,6,6,5,4)

    // out of range
    //private var distanceList: List<Int> = listOf(6)

    // in range
    //private var distanceList: List<Int> = listOf(1)

    private var distanceIndex: Int = 0

    override fun onStartBeaconDiscovery() {
        this.isScanning = true

        Log.d("Starting fake beacon emitter ...")
        timer = Timer("fakeBeaconEmitter", true).also {
            it.schedule(object : TimerTask() {
                override fun run() {
                    emitFakeBeacon("E4:4E:8F:23:7C:C3", "000000000088", distanceList.get((++distanceIndex).rem(distanceList.size)))
                }
            }, 0, 2000)
        }
    }

    override fun onStopBeaconDiscovery() {
        Log.d("Stopping fake beacon emitter ...")
        timer?.cancel()

        this.isScanning = false
    }

    private fun emitFakeBeacon(macAddress: String, instanceId: String, fakeBeaconDistance: Int) {
        val realm = Realm.getDefaultInstance()
        try {

            val fakeBeaconNamespaceId = Identifier.parse(context.getResources().getString(R.string.beaconNamespaceId))
            val fakeBeaconInstanceId = Identifier.parse(instanceId)

            val detachedEddystoneBeacon: EddystoneBeacon

            val eddystoneBeacon = EddystoneBeacon.getBeaconById(realm, macAddress)
            if (null != eddystoneBeacon) {
                detachedEddystoneBeacon = realm.copyFromRealm<EddystoneBeacon>(eddystoneBeacon)
            } else {
                detachedEddystoneBeacon = EddystoneBeacon(macAddress,
                        fakeBeaconNamespaceId.toHexString().substring(2), // remove leading '0x'
                        fakeBeaconInstanceId.toHexString().substring(2), // remove leading '0x'
                        context)
            }

            detachedEddystoneBeacon.currentDistance = fakeBeaconDistance
            Log.d("EddystoneBeacon detected at distance '$fakeBeaconDistance'!")

            detachedEddystoneBeacon.batteryVoltage = 123.toShort()
            detachedEddystoneBeacon.temperatureInFahrenheit = 72

            EddystoneBeacon.extractBeaconMetaDataFromCloud(detachedEddystoneBeacon)
        } finally {
            realm.close()
        }
    }

    companion object {
        private val Log = RoboLogger(StubBeaconDiscoveryProviderImpl::class.java)
    }
}
