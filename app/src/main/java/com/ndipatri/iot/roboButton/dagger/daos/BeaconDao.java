package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Ordering;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


public class BeaconDao {

    private ConcurrentHashMap<String, EddystoneBeacon> nearbyBeacons = new ConcurrentHashMap<>();

    public void putNearbyBeacon(final EddystoneBeacon foundBeacon) {
        nearbyBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    public List<EddystoneBeacon> getNearbyBeacons() {
        return Ordering.natural().immutableSortedCopy(nearbyBeacons.values());
    }

    public Optional<EddystoneBeacon> getClosestBeacon() {

        EddystoneBeacon closestBeacon = null;

        List<EddystoneBeacon> closestBeacons = Ordering.natural().leastOf(nearbyBeacons.values(), 1);

        if (closestBeacons.size() > 0) {
            closestBeacon = closestBeacons.get(0);
        }

        return Optional.fromNullable(closestBeacon);
    }

    public Optional<EddystoneBeacon> getNearbyBeacon(String hardwareAddress) {
        return Optional.fromNullable(nearbyBeacons.get(hardwareAddress));
    }

    public void deleteAll() {
        nearbyBeacons.clear();
    }

    public void delete(EddystoneBeacon beacon) {
        nearbyBeacons.remove(beacon.getHardwareAddress());
    }
}
