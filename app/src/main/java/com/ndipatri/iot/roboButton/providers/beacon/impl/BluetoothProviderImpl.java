package com.ndipatri.iot.roboButton.providers.beacon.impl;

import android.bluetooth.BluetoothAdapter;

public class BluetoothProviderImpl implements com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider {

    @Override
    public boolean isBluetoothSupported() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return isBluetoothSupported() && BluetoothAdapter.getDefaultAdapter().isEnabled();
    }
}
