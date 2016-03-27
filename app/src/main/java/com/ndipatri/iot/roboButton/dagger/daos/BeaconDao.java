package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.collect.ImmutableSet;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;


public class BeaconDao {

    private Map<String, EddystoneBeacon> nearbyBeacons = new HashMap<>();

    public void addNearbyBeacon(final EddystoneBeacon foundBeacon) {
        nearbyBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    public Set<EddystoneBeacon> getNearbyBeacons() {
        return ImmutableSet.copyOf(nearbyBeacons.values());
    }

    public Optional<EddystoneBeacon> getNearbyBeacon(String hardwareAddress) {
        return Optional.fromNullable(nearbyBeacons.get(hardwareAddress));
    }

    public void update(final EddystoneBeacon eddystoneBeacon) {
        addNearbyBeacon(eddystoneBeacon);
    }

    public void deleteAll() {
        nearbyBeacons.clear();
    }

    public void delete(EddystoneBeacon beacon) {
        nearbyBeacons.remove(beacon.getHardwareAddress());
    }
}
