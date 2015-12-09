package com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.support.annotation.Nullable;
import android.util.Log;
import android.widget.Toast;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.roboButton.utils.BusProvider;

import javax.inject.Inject;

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

        beaconDao.deleteAll();

        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        scanning = false;

        beaconDao.deleteAll();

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

            proximityBeaconHelper.retrieveBeaconDescription(beacon, new ProximityBeaconHelper.ProximityBeaconCallback<String>() {
                @Override
                public void onFailure() {
                    Log.d(TAG, "No description available for found beacon.");
                }

                @Override
                public void onSuccess(String responseValue) {
                    Log.d(TAG, "Description retrieved for found beacon!");

                    beacon.setDescription(responseValue);
                    beaconDao.update(beacon);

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

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();
}
