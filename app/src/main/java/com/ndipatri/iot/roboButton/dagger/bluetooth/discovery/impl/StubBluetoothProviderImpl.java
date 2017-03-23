package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class StubBluetoothProviderImpl implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    private static RoboLogger Log = new RoboLogger(StubBluetoothProviderImpl.class);

    @Override
    public boolean isBluetoothSupported() {
        return false;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return false;
    }
}
