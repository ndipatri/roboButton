package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class BluetoothProviderStub implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    private static RoboLogger Log = new RoboLogger(BluetoothProviderStub.class);

    @Override
    public boolean isBluetoothSupported() {
        return true;
    }

    @Override
    public boolean isBluetoothEnabled() {
        return true;
    }

    @Override
    public void startDiscovery() {
        // NO OP
    }

    @Override
    public void cancelDiscovery() {
        // NO OP
    }
}
