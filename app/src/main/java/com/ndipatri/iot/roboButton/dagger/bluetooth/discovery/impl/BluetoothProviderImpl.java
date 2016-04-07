package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.bluetooth.BluetoothAdapter;

import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class BluetoothProviderImpl implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    private static RoboLogger Log = new RoboLogger(BluetoothProviderImpl.class);

    private BluetoothAdapter bluetoothAdapter;

    public BluetoothProviderImpl() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
    }

    @Override
    public boolean isBluetoothSupported() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    @Override
    public boolean isBluetoothEnabled() {
        boolean isEnabled = false;

        if (bluetoothAdapter != null) {
            isEnabled = bluetoothAdapter.isEnabled();
        }

        return isEnabled;
    }

    @Override
    public void startDiscovery() {
        if (bluetoothAdapter != null && bluetoothAdapter.isEnabled()) {
            bluetoothAdapter.startDiscovery();
        }
    }

    @Override
    public void cancelDiscovery() {
        if (bluetoothAdapter != null && bluetoothAdapter.isEnabled()) {
            bluetoothAdapter.cancelDiscovery();
        }
    }
}
