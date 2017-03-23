package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.content.Context;

import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;

public class StubBeaconDiscoveryProviderImpl extends BeaconDiscoveryProvider {

    public StubBeaconDiscoveryProviderImpl(Context context, BeaconDao beaconDao, BeaconProximityHelper beaconProximityHelper) {
        super(context, beaconDao, beaconProximityHelper);
    }

    @Override
    protected void onStartBeaconDiscovery() {

    }

    @Override
    protected void onStopBeaconDiscovery() {

    }

    @Override
    public boolean isScanning() {
        return false;
    }
}
