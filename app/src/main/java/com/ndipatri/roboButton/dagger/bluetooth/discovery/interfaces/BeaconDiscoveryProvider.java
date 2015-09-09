package com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.events.BeaconLostEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;

import javax.inject.Inject;

public abstract class BeaconDiscoveryProvider {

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
    }

    public void startBeaconDiscovery(final boolean inBackground) {
        this.inBackground = inBackground;

        if (scanning) {
            // make this request idempotent
            return;
        }
        scanning = true;

        // The BeaconDao is a temporary storage for all presently discovered beacons.
        beaconDao.deleteAll();

        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        scanning = false;

        onStopBeaconDiscovery();
    }

    protected void processBeaconFound(EddystoneBeacon beacon) {
        beaconDao.createOrUpdateBeacon(beacon);
        bus.post(new BeaconFoundEvent(beacon));
    }

    protected void processBeaconLost(EddystoneBeacon beacon) {
        beaconDao.delete(beacon);
        bus.post(new BeaconLostEvent(beacon));
    }

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();
}
