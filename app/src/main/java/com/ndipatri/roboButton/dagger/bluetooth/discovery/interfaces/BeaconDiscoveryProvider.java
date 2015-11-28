package com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.util.Log;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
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

    protected Context context;

    protected boolean inBackground;

    @Inject
    protected BusProvider bus;

    @Inject
    protected BeaconDao beaconDao;

    public BeaconDiscoveryProvider(final Context context) {
        this.context = context;

        RBApplication.getInstance().getGraph().inject(this);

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

    protected void processBeaconFound(EddystoneBeacon beacon) {
        Log.d(TAG, "Found beacon! (" + beacon + "')");
        beaconDao.addNearbyBeacon(beacon);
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
