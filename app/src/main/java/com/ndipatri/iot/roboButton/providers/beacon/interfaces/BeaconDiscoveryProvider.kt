package com.ndipatri.iot.roboButton.providers.beacon.interfaces

import com.ndipatri.iot.roboButton.models.EddystoneBeacon

abstract class BeaconDiscoveryProvider {

    abstract val isScanning: Boolean

    protected abstract fun onStartBeaconDiscovery()

    protected abstract fun onStopBeaconDiscovery()

    init {
        EddystoneBeacon.declareAllLost()
    }

    fun startBeaconDiscovery() {

        if (isScanning) {
            // make this request idempotent
            return
        }

        onStartBeaconDiscovery()
    }

    fun stopBeaconDiscovery() {
        EddystoneBeacon.declareAllLost()
        onStopBeaconDiscovery()
    }
}
