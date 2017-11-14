package com.ndipatri.iot.roboButton.providers.beacon.interfaces

/**
 * The purpose for this abstraction is to allow for a testing provider which would
 * 'fake' bluetooth availability.
 */
interface BluetoothProvider {
    val isBluetoothSupported: Boolean
    val isBluetoothEnabled: Boolean
}
