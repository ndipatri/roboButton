package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.base.Predicate;
import com.google.common.collect.Collections2;
import com.google.common.collect.Ordering;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class BeaconDao {

    private static RoboLogger Log = new RoboLogger(BeaconDao.class);

    // NJD TODO - potential memory leak at some point.. not now. :-)
    // All beacons that have ever been detected by this application at any time.
    private ConcurrentHashMap<String, EddystoneBeacon> allKnownBeacons = new ConcurrentHashMap<>();

    // A beacon that is currently being detected by this application.
    public void updateBeacon(final EddystoneBeacon foundBeacon) {
        allKnownBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    public Optional<EddystoneBeacon> getBeacon(String hardwareAddress) {
        return Optional.fromNullable(allKnownBeacons.get(hardwareAddress));
    }

    public Collection<EddystoneBeacon> getAllBeacons() {
        return allKnownBeacons.values();
    }

    public void declareAllLost() {
        for (EddystoneBeacon beacon : allKnownBeacons.values()) {
            beacon.declareLost(this);
        }
    }

    private final Predicate<EddystoneBeacon> NEARBY_BEACONS_PREDICATE = new Predicate<EddystoneBeacon>() {
        @Override
        public boolean apply(EddystoneBeacon eddystoneBeacon) {
            return eddystoneBeacon.isInRange();
        }
    };

    private Collection<EddystoneBeacon> getNearbyBeacons() {
        return Collections2.filter(getAllBeacons(), NEARBY_BEACONS_PREDICATE);
    }

    // Beacons currently being detected by this application, sorted by distance - closest first.
    public List<EddystoneBeacon> getAllNearbyBeaconsOrderedByDistance() {
        return Ordering.natural().immutableSortedCopy(getNearbyBeacons());
    }

    /**
     * Not only in this beacon 'nearby', it's also within its own defined
     * distance threshold.
     * @return
     */
    public Optional<EddystoneBeacon> getClosestBeacon() {

        EddystoneBeacon closestBeacon = null;

        List<EddystoneBeacon> closestBeacons = Ordering.natural().leastOf(getAllNearbyBeaconsOrderedByDistance(), 1);

        if (closestBeacons.size() > 0) {
            closestBeacon = closestBeacons.get(0);
        }

        return Optional.fromNullable(closestBeacon);
    }
}
