package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.collect.Ordering;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;


public class BeaconDao {

    private ConcurrentHashMap<String, EddystoneBeacon> detectedBeacons = new ConcurrentHashMap<>();

    public void putNearbyBeacon(final EddystoneBeacon foundBeacon) {
        detectedBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    public List<EddystoneBeacon> getAllDetectedBeacons() {
        return Ordering.natural().immutableSortedCopy(detectedBeacons.values());
    }

    /**
     * Not only in this beacon 'nearby', it's also within its own defined
     * distance threshold.
     * @return
     */
    public Optional<EddystoneBeacon> getClosestBeaconWithinItsOwnThreshold() {

        EddystoneBeacon closestBeacon = null;

        List<EddystoneBeacon> closestBeacons = Ordering.natural().leastOf(detectedBeacons.values(), 1);

        if (closestBeacons.size() > 0) {
            closestBeacon = closestBeacons.get(0);
        }

        if (closestBeacon.getCurrentDistance().get() > closestBeacon.getDistanceThreshold()) {
            // Filter out nearby beacons that aren't within the given radius.'
            closestBeacon = null;
        }

        return Optional.fromNullable(closestBeacon);
    }

    public Optional<EddystoneBeacon> getDetectedBeacon(String hardwareAddress) {
        return Optional.fromNullable(detectedBeacons.get(hardwareAddress));
    }

    public void deleteAll() {
        detectedBeacons.clear();
    }

    public void delete(EddystoneBeacon beacon) {
        detectedBeacons.remove(beacon.getHardwareAddress());
    }
}
