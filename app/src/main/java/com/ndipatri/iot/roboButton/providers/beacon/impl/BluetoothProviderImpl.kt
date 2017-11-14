package com.ndipatri.iot.roboButton.providers.beacon.impl

import android.bluetooth.BluetoothAdapter

class BluetoothProviderImpl : com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider {

    override val isBluetoothSupported: Boolean
        get() = BluetoothAdapter.getDefaultAdapter() != null

    override val isBluetoothEnabled: Boolean
        get() = isBluetoothSupported && BluetoothAdapter.getDefaultAdapter().isEnabled
}
