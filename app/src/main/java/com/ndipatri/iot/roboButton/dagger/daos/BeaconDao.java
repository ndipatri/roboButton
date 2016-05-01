package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.base.Predicate;
import com.google.common.collect.Collections2;
import com.google.common.collect.Ordering;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * This DAO stores Beacons even once they are out of range and no longer detectable.  This is
 * for efficiency reasons as we are caching 'Google Proximity API' information and we don't
 * want to constantly re-query this information as beacons go in and out of range.
 */
public class BeaconDao {

    // NJD TODO - potential memory leak at some point.. not now. :-)
    // All beacons that have ever been detected by this application at any time.
    private ConcurrentHashMap<String, EddystoneBeacon> allKnownBeacons = new ConcurrentHashMap<>();

    // A beacon that is currently being detected by this application.
    public void putNearbyBeacon(final EddystoneBeacon foundBeacon) {
        allKnownBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    // Beacons currently being detected by this application, sorted by distance - closest first.
    // NJD TODO - This is realy useless . this should also use each beacon's own range to
    // determine if it nearby...
    public List<EddystoneBeacon> getAllNearbyBeaconsOrderedByDistance() {
        return Ordering.natural().immutableSortedCopy(getNearbyBeacons());
    }

    // NJD TODO - Need to use each beacon's own range to determine if it's nearby.. get rid of
    // OUT_OF_RANGE
    private final Predicate<EddystoneBeacon> NEARBY_BEACONS_PREDICATE = new Predicate<EddystoneBeacon>() {
        @Override
        public boolean apply(EddystoneBeacon eddystoneBeacon) {
            return eddystoneBeacon.getCurrentDistance() > EddystoneBeacon.OUT_OF_RANGE;
        }
    };
    private Collection<EddystoneBeacon> getNearbyBeacons() {
        return Collections2.filter(allKnownBeacons.values(), NEARBY_BEACONS_PREDICATE);
    }

    /**
     * Not only in this beacon 'nearby', it's also within its own defined
     * distance threshold.
     * @return
     */
    public Optional<EddystoneBeacon> getClosestBeaconWithinItsOwnThreshold() {

        EddystoneBeacon closestBeacon = null;

        List<EddystoneBeacon> closestBeacons = Ordering.natural().leastOf(getAllNearbyBeaconsOrderedByDistance(), 1);

        if (closestBeacons.size() > 0) {
            closestBeacon = closestBeacons.get(0);

            if (closestBeacon.getCurrentDistance() > closestBeacon.getDistanceThreshold()) {
                // Filter out nearby beacons that aren't within the given radius.'
                closestBeacon = null;
            }
        }

        return Optional.fromNullable(closestBeacon);
    }

    public Optional<EddystoneBeacon> getBeacon(String hardwareAddress) {
        return Optional.fromNullable(allKnownBeacons.get(hardwareAddress));
    }

    public void declareLost(EddystoneBeacon lostBeacon) {
        lostBeacon.setCurrentDistance(EddystoneBeacon.OUT_OF_RANGE);
        allKnownBeacons.put(lostBeacon.getHardwareAddress(), lostBeacon);
    }

    public void declareAllLost() {
        for (EddystoneBeacon beacon : allKnownBeacons.values()) {
            declareLost(beacon);
        }
    }
}
