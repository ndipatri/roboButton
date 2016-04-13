package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.util.Log;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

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

    protected boolean scanning = false;
    protected boolean inBackground;

    protected final Context context;
    protected final BusProvider bus;
    protected final BeaconDao beaconDao;
    protected final ProximityBeaconHelper proximityBeaconHelper;

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();

    public BeaconDiscoveryProvider(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        this.context = context;
        this.bus = bus;
        this.beaconDao = beaconDao;
        this.proximityBeaconHelper = proximityBeaconHelper;

        beaconDao.deleteAll();
    }

    public void startBeaconDiscovery(final boolean inBackground) {
        this.inBackground = inBackground;

        if (scanning) {
            // make this request idempotent
            return;
        }
        scanning = true;

        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        scanning = false;

        onStopBeaconDiscovery();
    }

    protected void processBeaconFound(final EddystoneBeacon beacon) {
        Log.d("Found beacon! (" + beacon + "')");

        // Some beacon information is stored in the Google Cloud so it's available to
        // all consumers of these beacons and is mutable.
        //
        // We could use Google's NearbyAPI, but since we're already using the ProximityAPI, we'll use that...
        //
        // We only do this when we first detect the nearby beacon
        if (!beaconDao.getNearbyBeacon(beacon.getHardwareAddress()).isPresent()) {

            beaconDao.addNearbyBeacon(beacon);

            Log.d("Retrieving beacon attachment...");

            retrieveBeaconInfoFromCloud(beacon);
        }

        // Since we've found a beacon, we immediately emit event.  If the above 'information' retrieval succeeds,
        // it will emit another.
        bus.post(new BeaconFoundEvent(beacon));
    }

    protected void processBeaconLost(EddystoneBeacon beacon) {
        Log.d("Lost beacon! (" + beacon + "')");
        beaconDao.delete(beacon);
        bus.post(new BeaconLostEvent(beacon));
    }

    protected void retrieveBeaconInfoFromCloud(final EddystoneBeacon beacon) {

        // We use the unauthorized version so the user isn't challenged in any way: the user's google account
        // doesn't have to be declared.
        proximityBeaconHelper.retrieveAttachment(beacon, new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {
            @Override
            public void onFailure() {
                Log.d("Exception while retrieving information for found beacon.");
            }

            @Override
            public void onSuccess(Optional<BeaconAttachment> beaconAttachment) {

                if (beaconAttachment.isPresent()) {
                    Log.d("Information retrieved for found beacon: '" + beaconAttachment.get() + "'.");

                    beacon.setDescription(beaconAttachment.get().getBeaconDescription());
                    beacon.setRange(beaconAttachment.get().getBeaconRange());
                    beaconDao.update(beacon);
                } else {
                    Log.d("No information exists for found beacon!");
                }

                bus.post(new BeaconFoundEvent(beacon));
            }
        });
    }

    protected Optional<EddystoneBeacon> getExistingBeacon(String hardwareAddress) {
        return beaconDao.getNearbyBeacon(hardwareAddress);
    }
}
