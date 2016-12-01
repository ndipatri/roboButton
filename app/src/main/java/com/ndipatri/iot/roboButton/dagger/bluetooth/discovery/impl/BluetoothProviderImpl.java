package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.bluetooth.BluetoothAdapter;

import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class BluetoothProviderImpl implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    private static RoboLogger Log = new RoboLogger(BluetoothProviderImpl.class);

    @Override
    public boolean isBluetoothSupported() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return isBluetoothSupported() && BluetoothAdapter.getDefaultAdapter().isEnabled();
    }
}
