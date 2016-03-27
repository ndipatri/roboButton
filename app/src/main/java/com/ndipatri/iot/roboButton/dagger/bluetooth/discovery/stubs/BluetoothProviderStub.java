package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

public class BluetoothProviderStub implements com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider {

    private static final String TAG = BluetoothProviderStub.class.getCanonicalName();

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
