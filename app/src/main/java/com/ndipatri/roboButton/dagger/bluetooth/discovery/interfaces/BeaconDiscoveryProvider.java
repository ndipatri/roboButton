package com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.util.Log;

import com.google.common.base.Optional;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.BeaconAttachment;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.utils.BusProvider;

/**
 *  Implementations of this class are responsible for beacon scanning.
 *
 *  Scanning can be 're-started' in either background or foreground mode.
 *
 *  As beacons are found and lost, their state are maintained by this class using the 'beaconDao'.
 *
 *  This class also emits the 'BeaconLost' and 'BeaconFound' events on the Otto bus.
 */
public abstract class BeaconDiscoveryProvider {

    private static final String TAG = BeaconDiscoveryProvider.class.getCanonicalName();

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
        Log.d(TAG, "Found beacon! (" + beacon + "')");

        // Some beacon information is stored in the Google Cloud so it's available to
        // all consumers of these beacons and is mutable.
        //
        // We could use Google's NearbyAPI, but since we're already using the ProximityAPI, we'll use that...
        //
        // We only do this when we first detect the nearby beacon
        if (!beaconDao.getNearbyBeacon(beacon.getHardwareAddress()).isPresent()) {

            beaconDao.addNearbyBeacon(beacon);

            Log.d(TAG, "Retrieving beacon attachment...");

            // NJD TODO PROXIMITY - REgister for NearbyMessages for this beacon


            /*
                This is a way to retrieve attachment by explicitly using ProximityAPI....  The
                alternative is to use NearbyAPI
                **/

                proximityBeaconHelper.retrieveBeaconAttachment(beacon, new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                    @Override
                    public void onFailure() {
                        Log.d(TAG, "Exception while retrieving description for found beacon.");
                    }

                    @Override
                    public void onSuccess(Optional<BeaconAttachment> beaconAttachment) {

                        if (beaconAttachment.isPresent()) {
                            Log.d(TAG, "Description retrieved for found beacon: '" + beaconAttachment.get() + "'.");

                            beacon.setDescription(beaconAttachment.get().getBeaconDescription());
                            beaconDao.update(beacon);
                        } else {
                            Log.d(TAG, "No description exists for found beacon!");
                        }

                        bus.post(new BeaconFoundEvent(beacon));
                    }
                });
        }

        // Since we've found a beacon, we immediately emit event.  If the above 'description' retrieval succeeds,
        // it will emit another.
        bus.post(new BeaconFoundEvent(beacon));
    }

    protected void processBeaconLost(EddystoneBeacon beacon) {
        Log.d(TAG, "Lost beacon! (" + beacon + "')");
        beaconDao.delete(beacon);
        bus.post(new BeaconLostEvent(beacon));
    }
}
