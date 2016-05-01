package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

import android.content.Context;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;

public class GenericBeaconDiscoveryProviderStub extends BeaconDiscoveryProvider implements GenericResourceDiscoveryHelper.ResourceDiscoveryListener<EddystoneBeacon> {

    private static final boolean SHOULD_CYCLE = false;
    private static final int MAX_RESOURCE_COUNT = 1;
    private static final long RESOURCE_DURATION = 10000; // for how long the resource is found
    private static final long NEW_RESOURCE_DISCOVER_INTERVAL = 3000; // how long the resource is lost
    private static final long STARTUP_DURATION = 1000; // how long the resource is found first

    private boolean isScanning = false;

    GenericResourceDiscoveryHelper<EddystoneBeacon> discoveryHelper;

    public GenericBeaconDiscoveryProviderStub(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        super(context, bus, beaconDao, proximityBeaconHelper);

        discoveryHelper =
                new GenericResourceDiscoveryHelper<>(SHOULD_CYCLE,
                                                     MAX_RESOURCE_COUNT,
                                                     RESOURCE_DURATION,
                                                     NEW_RESOURCE_DISCOVER_INTERVAL,
                                                     STARTUP_DURATION,
                                                     this); // listener
    }

    @Override
    public boolean isScanning() {
        return isScanning;
    }

    @Override
    protected void onStartBeaconDiscovery() {
        isScanning = true;
        discoveryHelper.startResourceDiscovery();
    }

    @Override
    protected void onStopBeaconDiscovery() {
        isScanning = false;
        discoveryHelper.stopResourceDiscovery();
    }

    @Override
    public void processResourceFound(EddystoneBeacon foundBeacon) {
        processBeaconFound(simulateCurrentDistance(foundBeacon));
        processBeaconFound(getEddystoneTelemetryBeacon(foundBeacon.getHardwareAddress(), foundBeacon.getNamespaceHex(), foundBeacon.getInstanceHex()));
    }

    private EddystoneBeacon getEddystoneTelemetryBeacon(String hardwareAddress, String namespace, String instance) {
        EddystoneBeacon updatedEddystoneBeacon = new EddystoneBeacon(hardwareAddress, namespace, instance, context);
        updatedEddystoneBeacon.setTemperature(75.2f);
        updatedEddystoneBeacon.setBatteryVoltage((short) 3);

        return simulateCurrentDistance(updatedEddystoneBeacon);
    }

    private EddystoneBeacon simulateCurrentDistance(EddystoneBeacon foundBeacon) {
        // For now, just assume the beacon is nearby
        foundBeacon.setCurrentDistance(20);

        return foundBeacon;
    }

    @Override
    public EddystoneBeacon createResource(String resourceIdSuffix) {
        String instanceString = "e7c091f6e5" + resourceIdSuffix;
        return new EddystoneBeacon(StubUtils.getRandomMacAddress(), "edd1ebeac04e5defa017", instanceString, context);
    }

    @Override
    public void processResourceLost(EddystoneBeacon lostBeacon) {
        processBeaconLost(lostBeacon);
    }
}
