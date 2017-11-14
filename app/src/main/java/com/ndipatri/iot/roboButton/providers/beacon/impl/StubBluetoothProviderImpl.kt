package com.ndipatri.iot.roboButton.providers.beacon.impl

import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider

class StubBluetoothProviderImpl : BluetoothProvider {

    override val isBluetoothSupported: Boolean
        get() = true

    override val isBluetoothEnabled: Boolean
        get() = true
}
