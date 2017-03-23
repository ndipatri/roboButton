package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.bluetooth.BluetoothAdapter;

public class BluetoothProviderImpl implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    @Override
    public boolean isBluetoothSupported() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return isBluetoothSupported() && BluetoothAdapter.getDefaultAdapter().isEnabled();
    }
}
