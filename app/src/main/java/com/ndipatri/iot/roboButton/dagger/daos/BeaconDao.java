package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.Collection;

import io.realm.Realm;
import io.realm.RealmResults;
import io.realm.Sort;

public class BeaconDao {

    public static final int BEACON_OUT_OF_RANGE_VALUE = 999;

    // It is assumed the passed Realm will be closed properly elsewhere.
    public Optional<EddystoneBeacon> getBeaconById(final Realm realm, final String hardwareAddress) {
        return Optional.fromNullable(realm.where(EddystoneBeacon.class)
                .equalTo("hardwareAddress", hardwareAddress)
                .findFirst());
    }

    // It is assumed the passed Realm will be closed properly elsewhere.
    public RealmResults<EddystoneBeacon> getAllBeacons(Realm realm) {
        return realm.where(EddystoneBeacon.class).findAll();
    }

    // It is assumed the passed Realm will be closed properly elsewhere.
    public Optional<EddystoneBeacon> getClosestBeacon(Realm realm) {
        return Optional.fromNullable(realm.where(EddystoneBeacon.class)
                .equalTo("inRange", true)
                .findAllSorted("currentDistance", Sort.ASCENDING)
                .first(null));
    }

    // It is assumed the passed Realm will be closed properly elsewhere.
    public RealmResults<EddystoneBeacon> getNearbyBeacons(Realm realm) {
        return realm.where(EddystoneBeacon.class)
                .equalTo("inRange", true)
                .findAll();
    }

    public RealmResults<EddystoneBeacon> getGeoLocatedBeacons(Realm realm) {
        return realm.where(EddystoneBeacon.class)
                .isNotNull("placeId")
                .findAll();
    }

    public RealmResults<EddystoneBeacon> getAllBeaconsOrderedByDistance(Realm realm) {
        return realm.where(EddystoneBeacon.class)
                .lessThan("currentDistance", BEACON_OUT_OF_RANGE_VALUE)
                .findAllSorted("currentDistance", Sort.ASCENDING);
    }

    public void declareAllLost() {
        Realm realm = Realm.getDefaultInstance();
        realm.executeTransactionAsync(realm1 -> {
            Collection<EddystoneBeacon> beacons = realm1.where(EddystoneBeacon.class).findAll();
            for (EddystoneBeacon beacon : beacons) {
                beacon.setCurrentDistance(BEACON_OUT_OF_RANGE_VALUE);
            };
            realm1.copyToRealmOrUpdate(beacons);
        });
        realm.close();
    }
}
