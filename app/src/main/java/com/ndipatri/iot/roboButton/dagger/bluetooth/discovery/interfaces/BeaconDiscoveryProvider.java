package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.MotionDetector;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;
import io.realm.Realm;

/**
 * Implementations of this class are responsible for beacon scanning.
 * <p>
 * Scanning can be 're-started' in either background or foreground mode.
 * <p>
 * As beacons are found and lost, their state are maintained by this class using the 'beaconDao'.
 * <p>
 * This class also emits the 'BeaconLost' and 'BeaconFound' events on the Otto bus.
 */
public abstract class BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(BeaconDiscoveryProvider.class);

    private final Subject<Boolean> discoverySubject = PublishSubject.create();

    protected final Context context;
    protected final BeaconDao beaconDao;
    protected final BeaconProximityHelper beaconProximityHelper;

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();
    public abstract boolean isScanning();

    public BeaconDiscoveryProvider(final Context context, final BeaconDao beaconDao, final BeaconProximityHelper beaconProximityHelper) {
        this.context = context;
        this.beaconDao = beaconDao;
        this.beaconProximityHelper = beaconProximityHelper;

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

        beaconProximityHelper.retrieveAttachment(beacon).subscribe(

                beaconAttachmentOptional -> {
                    if (beaconAttachmentOptional.isPresent()) {
                        BeaconAttachment beaconAttachment = beaconAttachmentOptional.get();

                        Log.d("Information retrieved for found beacon: '" + beaconAttachment + "'.");

                        updateBeacon(beacon,
                                beaconAttachment.getBeaconDescription(),
                                beaconAttachment.getBeaconRange(),
                                beaconAttachment.getPlaceId());

                    } else {
                        Log.d("No information exists for found beacon!");

                        updateBeacon(beacon,
                                beacon.getDescription(),
                                beacon.getDistanceThreshold(),
                                null);
                    }
                },

                throwable -> {

                    Log.d("Exception while retrieving information for found beacon.");

                    updateBeacon(beacon,
                            beacon.getDescription(),
                            beacon.getDistanceThreshold(),
                            null);
                });
    }

    protected void updateBeacon(EddystoneBeacon beacon, String description, int distanceThreshold, String placeId) {
        Log.d("Updating beacon (" + beacon + ").");

        beacon.setDescription(description);
        beacon.setDistanceThreshold(distanceThreshold);
        beacon.setPlaceId(placeId);

        Realm realm = Realm.getDefaultInstance();
        realm.executeTransactionAsync(realm1 -> {

            boolean beaconUpdated = true;
            Optional<EddystoneBeacon> existingBeaconOptional = beaconDao.getBeaconById(realm1, beacon.getHardwareAddress());
            if (existingBeaconOptional.isPresent()) {
                EddystoneBeacon existingBeacon = existingBeaconOptional.get();

                if (existingBeacon.getDistanceThreshold().equals(distanceThreshold) &&
                    existingBeacon.getDescription().equals(description) &&
                    existingBeacon.getBatteryVoltage().equals(beacon.getBatteryVoltage()) &&
                    existingBeacon.getTemperatureInFahrenheit().equals(beacon.getTemperatureInFahrenheit()) &&
                    existingBeacon.getCurrentDistance().equals(beacon.getCurrentDistance()) &&
                    (null != existingBeacon.getPlaceId() && existingBeacon.getPlaceId().equals(beacon.getPlaceId()))) {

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
