package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;


import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.RemoteException;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.altbeacon.beacon.Beacon;
import org.altbeacon.beacon.BeaconConsumer;
import org.altbeacon.beacon.BeaconManager;
import org.altbeacon.beacon.BeaconParser;
import org.altbeacon.beacon.Identifier;
import org.altbeacon.beacon.MonitorNotifier;
import org.altbeacon.beacon.RangeNotifier;
import org.altbeacon.beacon.Region;
import org.altbeacon.beacon.service.RangedBeacon;

import java.util.Collection;

import javax.inject.Inject;

public class AltBeaconDiscoveryProviderImpl {

    private static RoboLogger Log = new RoboLogger(GenericBeaconDiscoveryProviderImpl.class);

    protected BeaconManager beaconManager;

    protected Context context;

    protected boolean inSecureRegion = false;

    // We only authorize this Beacon for a short period.  After that it must
    // re-authorize by transmitting another advertisement.
    private final static int BEACON_AUTHORIZATION_INTERVAL_SECONDS = 5;

    // You only want to allow for 'one-touch' disarming when the beacon is VERY
    // close to the HomeHub.
    private final static double BEACON_SECURE_DISTANCE_THRESHOLD_LOW_METERS = .003;
    private final static double BEACON_SECURE_DISTANCE_THRESHOLD_HIGH_METERS = .01;

    // This will be used to expire beacon security...
    Handler handler;

    @Inject
    BusProvider bus;

    public AltBeaconDiscoveryProviderImpl(Context context) {
        this.context = context;
        this.handler = new Handler();
        RBApplication.getInstance().getGraph().inject(this);

        startScanning();
    }

    public boolean isInSecureRegion() {
        return inSecureRegion;
    }

    public void startScanning() {

        Log.d("Beginning to scan for authorized beacons ...");

        BluetoothManager mBluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (mBluetoothManager != null) {
            BluetoothAdapter mBluetoothAdapter = null;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR2) {
                mBluetoothAdapter = mBluetoothManager.getAdapter();
                mBluetoothAdapter.enable();

                beaconManager = BeaconManager.getInstanceForApplication(context);

                // Detect the main Eddystone identifier (UID) frame:
                beaconManager.getBeaconParsers().add(new BeaconParser().
                        setBeaconLayout("s:0-1=feaa,m:2-2=00,p:3-3:-41,i:4-13,i:14-19"));

                beaconManager.bind(new BeaconConsumer() {
                    @Override
                    public void onBeaconServiceConnect() {
                        Log.d("onBeaconServieConnected(): Connected!");
                        Region region = new Region("all-beacons-region", null, null, null);

                        // NJD TODO - need to implement a means of registering phones and associating
                        // them with their HomeHub... this could either go through the backend (and use
                        // the xfinityHome mobile app.. or done explicitly with HomeHub.
                        Identifier nicksBeaconNamespaceId = Identifier.parse("0x4f0e468380a862a18008");
                        Identifier nicksBeaconInstanceId = Identifier.parse("0x000000000020");
                        //Region region = new Region("nicks-beacon-region", nicksBeaconNamespaceId, nicksBeaconInstanceId, null);

                        beaconManager.addMonitorNotifier(monitorNotifier);
                        try {
                            beaconManager.startMonitoringBeaconsInRegion(region);
                        } catch (RemoteException e) {
                            Log.e("Unable to start monitoring for beacons.", e);

                            // NJD TODO - need retry logic here.
                        }
                    }

                    @Override
                    public Context getApplicationContext() {
                        return RBApplication.getInstance().getApplicationContext();
                    }

                    @Override
                    public void unbindService(ServiceConnection serviceConnection) {
                        RBApplication.getInstance().getApplicationContext().unbindService(serviceConnection);
                    }

                    @Override
                    public boolean bindService(Intent intent, ServiceConnection serviceConnection, int i) {
                        return RBApplication.getInstance().getApplicationContext().bindService(intent, serviceConnection, i);
                    }
                });
            }
        }
    }

    protected MonitorNotifier monitorNotifier = new MonitorNotifier() {
        @Override
        public void didEnterRegion(Region region) {
            Log.d("Region entered= '" + region + "'.");

            // Start ranging this beacon....
            regionEntered(region);
        }

        @Override
        public void didExitRegion(Region region) {
            Log.d("Region exited= '" + region + "'.");

            regionExited(region);
        }

        @Override
        public void didDetermineStateForRegion(int regionState, Region region) {
            if (regionState == MonitorNotifier.INSIDE) {
                regionEntered(region);
            } else if (regionState == MonitorNotifier.INSIDE) {
                regionExited(region);
            }
        }

        protected void regionExited(Region region) {
            try {
                inSecureRegion = false;
                beaconManager.stopRangingBeaconsInRegion(region);
                // NJD TODO
                //bus.post(new SecureRegionUpdated());
            } catch (RemoteException e) {
                Log.e("Unable to stop ranging.", e);
            }
        }

        protected void regionEntered(Region region) {
            try {
                beaconManager.addRangeNotifier(rangeNotifier);
                RangedBeacon.setSampleExpirationMilliseconds(3000);
                beaconManager.startRangingBeaconsInRegion(region);
            } catch (RemoteException e) {
                Log.e("Unable to start ranging.", e);
            }
        }
    };

    protected RangeNotifier rangeNotifier = new RangeNotifier() {
        @Override
        public void didRangeBeaconsInRegion(Collection<Beacon> nearbyBeacons, Region region) {

            Log.d("Ranging update.  Nearby Beacons='" + nearbyBeacons + "', Region='" + region + "'.");
            boolean beaconsWithinSecureThreshold = true;

            if (nearbyBeacons.size() > 0) {
                Beacon firstBeacon = nearbyBeacons.iterator().next();

                // Implement "Schmitt Trigger" : the threshold to enter the secure beacon zone is
                // different than the threshold to exit the secure beacon zone.. this prevents
                // flip-flopping.. much like cell handoffs.

                Log.d("Beacon distance= '" + firstBeacon.getDistance() + "'.");
                double beaconDistance = firstBeacon.getDistance();
                beaconsWithinSecureThreshold =
                        beaconDistance < (inSecureRegion ? BEACON_SECURE_DISTANCE_THRESHOLD_HIGH_METERS :
                                BEACON_SECURE_DISTANCE_THRESHOLD_LOW_METERS);
            }

            if (beaconsWithinSecureThreshold) {
                Log.d("Beacon is within range.. We're secure!");
                inSecureRegion = true;

                // We only want to use this particular beacon advertisement as a surrogate
                // secure factor for a short period of time.
                handler.removeCallbacks(beaconAuthorizationRunnable);
                handler.postDelayed(beaconAuthorizationRunnable, BEACON_AUTHORIZATION_INTERVAL_SECONDS * 1000);

                // NJD TODO
                //bus.post(new SecureRegionUpdated());
            } else {
                Log.d("Beacon is out of range.. We need to require PIN again!");
                inSecureRegion = false;
                // NJD TODO
                //bus.post(new SecureRegionUpdated());
            }
        }
    };

    protected Runnable beaconAuthorizationRunnable = new Runnable() {
        @Override
        public void run() {
            Log.d("Expiring beacon security.");
            inSecureRegion = false;
            // NJD TODO
            //bus.post(new SecureRegionUpdated());
        }
    };

}
