package com.ndipatri.iot.roboButton.providers.beacon.impl;

import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class StubBluetoothProviderImpl implements BluetoothProvider {

    private static RoboLogger Log = new RoboLogger(StubBluetoothProviderImpl.class);

    @Override
    public boolean isBluetoothSupported() {
        return true;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return true;
    }
}
