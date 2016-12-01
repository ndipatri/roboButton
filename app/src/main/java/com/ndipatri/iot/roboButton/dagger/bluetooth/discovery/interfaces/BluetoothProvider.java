package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

/**
 * The purpose for this abstraction is to allow for a testing provider which would
 * 'fake' bluetooth availability.
 */
public interface BluetoothProvider {
    boolean isBluetoothSupported();
    boolean isBluetoothEnabled();
}
