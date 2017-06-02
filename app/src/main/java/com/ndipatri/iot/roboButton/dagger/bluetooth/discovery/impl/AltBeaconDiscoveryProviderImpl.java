package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.RemoteException;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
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

import io.realm.Realm;

public class AltBeaconDiscoveryProviderImpl extends BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(AltBeaconDiscoveryProviderImpl.class);

    protected BeaconManager beaconManager;

    protected Context context;

    protected BeaconDao beaconDao;

    protected BeaconProximityHelper beaconProximityHelper;

    private boolean isConnectedToBeaconService = false;
    private boolean isScanning = false;

    private Region scanRegion;

    public AltBeaconDiscoveryProviderImpl(Context context, BeaconDao beaconDao, BeaconProximityHelper beaconProximityHelper) {
        super(context, beaconDao, beaconProximityHelper);
        this.context = context;
        this.beaconDao = beaconDao;
        this.beaconProximityHelper = beaconProximityHelper;

        RBApplication.getInstance().getGraph().inject(this);

        initializeRegion();
        initializeBeaconManager();
    }

    protected void initializeBeaconManager() {

        BluetoothManager mBluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (mBluetoothManager != null) {
            BluetoothAdapter mBluetoothAdapter = null;
            mBluetoothAdapter = mBluetoothManager.getAdapter();
            mBluetoothAdapter.enable();

            beaconManager = BeaconManager.getInstanceForApplication(context);
            beaconManager.setForegroundScanPeriod(5000);
            beaconManager.setBackgroundScanPeriod(5000);

            // Detect the main identifier (UID) frame:
            beaconManager.getBeaconParsers().add(new BeaconParser().setBeaconLayout(BeaconParser.EDDYSTONE_UID_LAYOUT));

            // Detect the telemetry (TLM) frame:
            beaconManager.getBeaconParsers().add(new BeaconParser().setBeaconLayout(BeaconParser.EDDYSTONE_TLM_LAYOUT));

            beaconManager.bind(beaconConsumer);
        }
    }

    private void initializeRegion() {
        Identifier nicksBeaconNamespaceId = Identifier.parse(context.getResources().getString(R.string.beaconNamespaceId));
        scanRegion = new Region("nicks-beacon-region", nicksBeaconNamespaceId, null, null);
    }

    @Override
    protected void onStartBeaconDiscovery() {
        Log.d("Starting AltBeacon discovery...");

        isScanning = true;

        // if not connected to service, scanning will start once
        // we are connected...
        if (isConnectedToBeaconService) {
            startAltBeaconMonitoring();
        }
    }

    private void startAltBeaconMonitoring() {
        beaconManager.addMonitorNotifier(monitorNotifier);
        try {
            beaconManager.startMonitoringBeaconsInRegion(scanRegion);
        } catch (RemoteException e) {
            Log.e("BLE scan service not yet bound.", e);
        }
    }

    @Override
    protected void onStopBeaconDiscovery() {
        Log.d("Stopping AltBeacon discovery...");

        beaconManager.removeAllMonitorNotifiers();
        beaconManager.removeAllRangeNotifiers();
        try {
            if (beaconManager.isBound(beaconConsumer)) {
                beaconManager.stopMonitoringBeaconsInRegion(scanRegion);
                beaconManager.stopRangingBeaconsInRegion(scanRegion);
            }
        } catch (RemoteException e) {
            Log.e("BLE scan service not yet bound.", e);
        }

        isScanning = false;
    }

    @Override
    public boolean isScanning() {
        return isScanning;
    }

    BeaconConsumer beaconConsumer = new BeaconConsumer() {
        @Override
        public void onBeaconServiceConnect() {
            Log.d("onBeaconServieConnected(): Connected!");

            isConnectedToBeaconService = true;

            if (isScanning && beaconManager.getMonitoringNotifiers().isEmpty()) {
                // we're supposed to be monitoring but we're not...
                startAltBeaconMonitoring();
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
    };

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

        protected void regionEntered(Region region) {
            try {
                beaconManager.addRangeNotifier(rangeNotifier);
                beaconManager.startRangingBeaconsInRegion(region);
            } catch (RemoteException e) {
                Log.e("Unable to start ranging.", e);
            }
        }

        protected void regionExited(Region region) {
            try {
                beaconManager.stopRangingBeaconsInRegion(region);
                beaconDao.declareAllLost();
            } catch (RemoteException e) {
                Log.e("Unable to stop ranging.", e);
            }
        }
    };

    protected RangeNotifier rangeNotifier = (nearbyBeacons, region) -> {

        Log.d("Ranging update.  Nearby Beacons='" + nearbyBeacons + "', Region='" + region + "'.");

        for (Beacon nearbyBeacon : nearbyBeacons) {
            processNearbyBeacon(nearbyBeacon);
        }
    };

    protected void processNearbyBeacon(Beacon nearbyBeacon) {
        // UID Frame
        if (nearbyBeacon.getServiceUuid() == 0xfeaa && nearbyBeacon.getBeaconTypeCode() == 0x00) {

            Realm realm = Realm.getDefaultInstance();
            try {

                Identifier namespaceId = nearbyBeacon.getId1();
                String namespaceIdHex = namespaceId.toHexString().substring(2);

                Identifier instanceId = nearbyBeacon.getId2();
                String instanceIdHex = instanceId.toHexString().substring(2);

                EddystoneBeacon detachedEddystoneBeacon;

                Optional<EddystoneBeacon> eddystoneBeaconOptional = beaconDao.getBeaconById(realm, nearbyBeacon.getBluetoothAddress());
                if (eddystoneBeaconOptional.isPresent()) {
                    detachedEddystoneBeacon = realm.copyFromRealm(eddystoneBeaconOptional.get());

                    // this might have changed
                    detachedEddystoneBeacon.setNamespaceHex(namespaceIdHex);
                    detachedEddystoneBeacon.setInstanceHex(instanceIdHex);
                } else {
                    detachedEddystoneBeacon =
                            new EddystoneBeacon(nearbyBeacon.getBluetoothAddress(),
                                    namespaceIdHex,
                                    instanceIdHex,
                                    context);
                }

                int currentDistance = (int) nearbyBeacon.getDistance();
                detachedEddystoneBeacon.setCurrentDistance(currentDistance);
                Log.d("EddystoneBeacon detected at distance '" + currentDistance + "', (" + detachedEddystoneBeacon + "), (rssi='" + nearbyBeacon.getRssi() + "')!");

                // Do we have telemetry data?
                if (nearbyBeacon.getExtraDataFields().size() > 0) {
                    long batteryMilliVolts = nearbyBeacon.getExtraDataFields().get(1);
                    detachedEddystoneBeacon.setBatteryVoltage((short) batteryMilliVolts);

                    int tempFahenheit = (int) ((nearbyBeacon.getExtraDataFields().get(2)) / 100);
                    detachedEddystoneBeacon.setTemperature(tempFahenheit);
                }

                processBeaconFound(detachedEddystoneBeacon);
            } finally {
                realm.close();
            }
        }
    }
}
