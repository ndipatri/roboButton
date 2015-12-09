package com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs;

import android.content.Context;
import android.os.Handler;
import android.util.Log;
import android.widget.Toast;

import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.utils.BusProvider;
import com.ndipatri.roboButton.utils.ByteUtils;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * 10 seconds after starting, this stub will emit a RegionFound event.  30 seconds after that, it will
 * emit a RegionLost event.
 *
 * This behavior will continue regardless of background 'mode'
 */


/**
modify this so it can stay in eddystoneBeacon .. becuase i want to test the case where i background
the appa nd come back and see no fragment becuase the MainActivty only creates the fragment wit
a ButtonDisvoeryEvent (not ButtonUpdateEvent as before)
 **/


public class GenericBeaconDiscoveryProviderStub extends BeaconDiscoveryProvider {

    private static final String TAG = GenericBeaconDiscoveryProviderStub.class.getCanonicalName();

    // If true, will repeat the 'lost-found-lost' cycle... otherwise, will only do once.
    public static final boolean SHOULD_CYCLE = true;

    public static final int MAX_BEACON_COUNT = 2;

    public static final  long BEACON_FOUND_INTERVAL = 10000; // how long the beacon is found

    public static final long BEACON_LOST_INTERVAL = 5000; // how long the beacon is lost

    public static final long STARTUP_INTERVAL = 1000; // how long the beacon is found first

    private Handler mainThreadHandler = new Handler();

    private List<EddystoneBeacon> nearbyBeacons = new ArrayList<>();

    private List<EddystoneBeacon> beaconPool = new ArrayList<>();

    private List<Runnable> lostRunnables = new ArrayList<>();

    public GenericBeaconDiscoveryProviderStub(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        super(context, bus, beaconDao, proximityBeaconHelper);

        fillBeaconPool();
    }

    private void fillBeaconPool() {
        for (int count=0; count<MAX_BEACON_COUNT; count++) {

            String instanceString = "e7c091f6d6" + ByteUtils.convertBytesToHex(new byte[] {(byte)count});
            beaconPool.add(new EddystoneBeacon(StubUtils.getRandomMacAddress(), "edd1ebeac04e5defa017", instanceString));
        }
    }

    @Override
    protected void onStartBeaconDiscovery() {

        removeAllCallbacks();

        Log.d(TAG, "Beginning Beacon Monitoring Process...");

        mainThreadHandler.postDelayed(beaconFoundRunnable, STARTUP_INTERVAL);
    }

    @Override
    protected void onStopBeaconDiscovery() {}

    private void removeAllCallbacks() {
        mainThreadHandler.removeCallbacks(beaconFoundRunnable);
        for (Runnable beaconLostRunnable : lostRunnables) {
            mainThreadHandler.removeCallbacks(beaconLostRunnable);
        }
        lostRunnables.clear();
    }

    private Runnable beaconFoundRunnable = new Runnable() {

        @Override
        public void run() {
            if (scanning) {
                Toast.makeText(context, "Beacon eddystoneBeacon found.", Toast.LENGTH_SHORT).show();
                if (nearbyBeacons.size() < MAX_BEACON_COUNT) {
                    final EddystoneBeacon foundBeacon = simulateFoundBeacon();

                    // Depending on 'SHOULD_CYCLE' we decide if beacon will eventually become lost.
                    // This is test code.. it's meant to be recompiled with value below for various behaviors.
                    //noinspection ConstantConditions
                    if (SHOULD_CYCLE) {
                        Runnable lostRunnable = getBeaconLostRunnable(foundBeacon);
                        mainThreadHandler.postDelayed(lostRunnable, BEACON_FOUND_INTERVAL * (nearbyBeacons.size() + 1));
                        lostRunnables.add(lostRunnable);
                    } else {
                        // beacon is to remain present indefinitely
                    }

                    // We keep finding new beacons until we hit 'MAX_BEACON_COUNT'
                    if (nearbyBeacons.size() < MAX_BEACON_COUNT) {
                        mainThreadHandler.postDelayed(beaconFoundRunnable, BEACON_FOUND_INTERVAL);
                    }
                }
            }
        }
    };

    private Runnable getBeaconLostRunnable(final EddystoneBeacon beaconToBecomeLost) {
        return new Runnable() {
            @Override
            public void run() {
                if (scanning) {
                    Toast.makeText(context, "Beacon eddystoneBeacon lost.", Toast.LENGTH_SHORT).show();
                    simulateLostBeacon(beaconToBecomeLost);

                    mainThreadHandler.postDelayed(beaconFoundRunnable, BEACON_LOST_INTERVAL);
                }
            }
        };
    }

    private EddystoneBeacon simulateFoundBeacon() {

        EddystoneBeacon foundBeacon = beaconPool.remove(0);
        nearbyBeacons.add(foundBeacon);

        // Beacon update without telemetry
        processBeaconFound(foundBeacon);

        // Beacon update with telemetry
        processBeaconFound(getEddystoneTelemetryBeacon(foundBeacon.getHardwareAddress(), foundBeacon.getNamespaceHex(), foundBeacon.getInstanceHex()));

        return foundBeacon;
    }

    private void simulateLostBeacon(EddystoneBeacon beaconToBecomeLost) {
        nearbyBeacons.remove(beaconToBecomeLost);
        beaconPool.add(beaconToBecomeLost);

        processBeaconLost(beaconToBecomeLost);
    }

    private EddystoneBeacon getEddystoneTelemetryBeacon(String hardwareAddress, String namespace, String instance) {
        EddystoneBeacon eddystoneBeacon = new EddystoneBeacon(hardwareAddress, namespace, instance);
        eddystoneBeacon.setRssi(10);
        eddystoneBeacon.setTxPower(20);
        eddystoneBeacon.setTemperature(75.2f);
        eddystoneBeacon.setBatteryVoltage((short) 3);

        return eddystoneBeacon;
    }
}
