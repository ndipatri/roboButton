package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;
import android.util.Log;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import java.util.Set;

import javax.inject.Inject;

/**
 * This class will begin scanning for buttons if at least one nearby beacon is found.
 *
 * This class will stop scanning for buttons if the last nearby beacon is lost.
 *
 * Implementations of this class will handle starting and stopping button discovery
 * (@see _startButtonDiscovery() and @see _stopButtonDiscovery())
 *
 * Implementations of this class are also responsible for spawning their own ButtonCommunicator; this class is only
 * concerned with button discovery.
 */
public abstract class ButtonDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(ButtonDiscoveryProvider.class);

    protected boolean discovering = false;

    @Inject
    protected BluetoothProvider bluetoothProvider;

    @Inject
    protected BusProvider bus;

    @Inject
    BeaconDao beaconDao;

    protected Context context;

    private BusProxy busProxy = new BusProxy();

    public ButtonDiscoveryProvider(Context context) {
        this.context = context;

        RBApplication.getInstance().getGraph().inject(this);

        bus.register(busProxy);
    }

    private class BusProxy {

        @Subscribe
        public void onBeaconFound(BeaconFoundEvent beaconFoundEvent) {

            // Make sure at last one beacon is present ...
            Set<EddystoneBeacon> nearbyBeacons = beaconDao.getNearbyBeacons();
            if (!nearbyBeacons.isEmpty()) {
                Log.d("At least one beacon nearby.. Starting button discovery.");
                startButtonDiscovery();
            }
        }

        @Subscribe
        public void onBeaconLost(BeaconLostEvent beaconLostEvent) {

            Log.d("ButtonLost: ('" + beaconLostEvent.getEddystoneBeacon().toString() + "'.)");

            // See if all beacons have been lost...
            Set<EddystoneBeacon> beacons = beaconDao.getNearbyBeacons();
            if (beacons.isEmpty()) {
                Log.d("No nearby beacons.. Stopping button discovery.");
                stopButtonDiscovery();
            }
        }
    }

    public void startButtonDiscovery() {

        if (discovering) {
            // make this request idempotent
            return;
        }
        this.discovering = true;

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            _startButtonDiscovery();
        } else {
            discovering = false;
        }
    }

    public void stopButtonDiscovery() {
        this.discovering = false;

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            _stopButtonDiscovery();
        }
    }

    protected abstract void _startButtonDiscovery();

    protected abstract void _stopButtonDiscovery();
}
