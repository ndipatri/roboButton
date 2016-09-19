package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import rx.functions.Action1;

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

    protected final Context context;
    protected final BusProvider bus;
    protected final BeaconDao beaconDao;
    protected final ProximityBeaconHelper proximityBeaconHelper;

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();
    public abstract boolean isScanning();

    public BeaconDiscoveryProvider(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        this.context = context;
        this.bus = bus;
        this.beaconDao = beaconDao;
        this.proximityBeaconHelper = proximityBeaconHelper;

        beaconDao.declareAllLost();
    }

    public void startBeaconDiscovery() {

        if (isScanning()) {
            // make this request idempotent
            return;
        }

        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        beaconDao.declareAllLost();
        onStopBeaconDiscovery();
    }

    protected void processBeaconFound(final EddystoneBeacon beacon) {
        Log.d("Found beacon! (" + beacon + "')");

        // Some beacon information is stored in the Google Cloud so it's available to
        // all consumers of these beacons and is mutable.
        //
        // We could use Google's NearbyAPI, but it has requirements on the foregrounded-ness of
        // our app, so we use the ProximityAPI, particularly since we're already using it...
        //
        retrieveBeaconInfoFromCloud(beacon);
    }

    protected void processBeaconLost(EddystoneBeacon beacon) {
        Log.d("Lost beacon! (" + beacon + "')");
        beaconDao.declareLost(beacon);
        bus.post(new BeaconLostEvent(beacon));
    }

    protected void retrieveBeaconInfoFromCloud(final EddystoneBeacon beacon) {

        // We use the unauthorized version so the user isn't challenged in any way: the user's google account
        // doesn't have to be declared.

        proximityBeaconHelper.retrieveAttachment(beacon)
                .subscribe(
                        new Action1<BeaconAttachment>() {
                            @Override
                            public void call(BeaconAttachment beaconAttachment) {
                                if (null != beaconAttachment) {
                                    Log.d("Information retrieved for found beacon: '" + beaconAttachment + "'.");

                                    updateBeaconAndPostEvent(beacon,
                                            beaconAttachment.getBeaconDescription(),
                                            beaconAttachment.getBeaconRange());

                                } else {
                                    Log.d("No information exists for found beacon!");

                                    updateBeaconAndPostEvent(beacon,
                                            beacon.getDescription(),
                                            beacon.getDistanceThreshold());
                                }
                            }
                        }, new Action1<Throwable>() {
                            @Override
                            public void call(Throwable throwable) {

                                Log.d("Exception while retrieving information for found beacon.");

                                updateBeaconAndPostEvent(beacon,
                                        beacon.getDescription(),
                                        beacon.getDistanceThreshold());
                            }
                        });
    }

    protected void updateBeaconAndPostEvent(EddystoneBeacon beacon, String description, int distanceThreshold) {
        beacon.setDescription(description);
        beacon.setDistanceThreshold(distanceThreshold);

        beaconDao.putNearbyBeacon(beacon);
        bus.post(new BeaconFoundEvent(beacon));
    }

    protected Optional<EddystoneBeacon> getExistingBeacon(String hardwareAddress) {
        return beaconDao.getBeacon(hardwareAddress);
    }
}
