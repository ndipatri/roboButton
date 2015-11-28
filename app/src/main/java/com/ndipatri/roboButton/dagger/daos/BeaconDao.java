package com.ndipatri.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.collect.ImmutableSet;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;

public class BeaconDao {

    private static final String TAG = BeaconDao.class.getCanonicalName();

    @Inject BusProvider bus;

    private Map<String, EddystoneBeacon> nearbyBeacons = new HashMap<>();

    public BeaconDao() {
        RBApplication.getInstance().getGraph().inject(this);

        bus.register(this);
    }

    public void addNearbyBeacon(final EddystoneBeacon foundBeacon) {
        nearbyBeacons.put(foundBeacon.getHardwareAddress(), foundBeacon);
    }

    public Set<EddystoneBeacon> getNearbyBeacons() {
        return ImmutableSet.copyOf(nearbyBeacons.values());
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
