package com.ndipatri.iot.roboButton.providers.beacon.interfaces;

import android.content.Context;

import com.google.common.base.Optional;
import com.ndipatri.iot.googleproximity.GoogleProximity;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.models.RoboButtonAttachment;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import io.reactivex.MaybeObserver;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;
import io.realm.Realm;

public abstract class BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(BeaconDiscoveryProvider.class);

    private final Subject<Boolean> discoverySubject = PublishSubject.create();

    protected final Context context;
    protected final BeaconDao beaconDao;

    protected abstract void onStartBeaconDiscovery();

    protected abstract void onStopBeaconDiscovery();

    public abstract boolean isScanning();

    public BeaconDiscoveryProvider(final Context context, final BeaconDao beaconDao) {
        this.context = context;
        this.beaconDao = beaconDao;

        beaconDao.declareAllLost();
    }

    public Observable<Boolean> getBeaconDiscoveryStateChange() {
        return discoverySubject.distinctUntilChanged();
    }

    public void startBeaconDiscovery() {

        if (isScanning()) {
            // make this request idempotent
            return;
        }

        discoverySubject.onNext(true);
        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        beaconDao.declareAllLost();
        onStopBeaconDiscovery();
        discoverySubject.onNext(false);
    }

    // It is assumed the passed beacon is a DTO (detached)
    protected void processBeaconFound(final EddystoneBeacon beacon) {
        Log.d("Found beacon! (" + beacon + "')");

        // Some beacon information is stored in the Google Cloud so it's available to
        // all consumers of these beacons and is mutable.
        //
        // We could use Google's NearbyAPI, but it has requirements on the foregrounded-ness of
        // our app, so we use the ProximityAPI, particularly since we're already using it...
        //

        // We use the unauthorized version so the user isn't challenged in any way: the user's google account
        // doesn't have to be declared.

        GoogleProximity.getInstance().retrieveAttachment(beacon.getAdvertiseId()).subscribe(new MaybeObserver<String[]>() {
            @Override
            public void onSubscribe(Disposable d) {}

            @Override
            public void onSuccess(String[] beaconAttachment) {

                RoboButtonAttachment roboButtonAttachment = new RoboButtonAttachment(beaconAttachment);

                Log.d("Information retrieved for found beacon: '" + beaconAttachment + "'.");

                beacon.setDescription(roboButtonAttachment.getDescription());
                beacon.setDistanceThreshold(roboButtonAttachment.getDistanceThreshold());
                beacon.setPlaceId(roboButtonAttachment.getPlaceId());

                updateBeacon(beacon);
            }

            @Override
            public void onError(Throwable e) {
                Log.e("Error while retrieving attachment.", e);

                updateBeacon(beacon);
            }

            @Override
            public void onComplete() {
                Log.d("No attachment exists for found beacon! Assuming default values.");

                RoboButtonAttachment defaultAttachment = new RoboButtonAttachment();

                beacon.setDescription(defaultAttachment.getDescription());
                beacon.setDistanceThreshold(defaultAttachment.getDistanceThreshold());
                beacon.setPlaceId(defaultAttachment.getPlaceId());

                updateBeacon(beacon);
            }
        });
    }

    protected void updateBeacon(EddystoneBeacon beacon) {
        Log.d("Updating beacon (" + beacon + ").");

        Realm realm = Realm.getDefaultInstance();
        realm.executeTransactionAsync(realm1 -> {

            boolean beaconUpdated = true;
            Optional<EddystoneBeacon> existingBeaconOptional = beaconDao.getBeaconById(realm1, beacon.getHardwareAddress());
            if (existingBeaconOptional.isPresent()) {
                EddystoneBeacon existingBeacon = existingBeaconOptional.get();

                if (existingBeacon.getDistanceThreshold().equals(beacon.getDistanceThreshold()) &&
                        existingBeacon.getNamespaceHex().equals(beacon.getNamespaceHex()) &&
                        existingBeacon.getInstanceHex().equals(beacon.getInstanceHex()) &&
                        existingBeacon.getDescription().equals(beacon.getDescription()) &&
                        existingBeacon.getBatteryVoltage().equals(beacon.getBatteryVoltage()) &&
                        existingBeacon.getTemperatureInFahrenheit().equals(beacon.getTemperatureInFahrenheit()) &&
                        existingBeacon.getCurrentDistance().equals(beacon.getCurrentDistance()) &&
                        ((null != beacon.getPlaceId()) && existingBeacon.getPlaceId().equals(beacon.getPlaceId()))) {

                    beaconUpdated = false;
                }
            }

            if (beaconUpdated) {
                Log.d("Detected beacon update.");
                realm1.copyToRealmOrUpdate(beacon);
            } else {
                Log.d("Ignoring redundant beacon update.");
            }
        });
        realm.close();
    }
}
