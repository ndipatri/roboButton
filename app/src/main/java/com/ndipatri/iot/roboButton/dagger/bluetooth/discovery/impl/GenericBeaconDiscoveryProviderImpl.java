package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.ParcelUuid;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.ByteUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * When 'startBeaconDiscovery()' is called, this class will perform a scan for a defined period of time looking for Regions.
 * A EddystoneBeacon is considered 'Found' only if its RSSI is above a threshold.  If a previously found EddystoneBeacon's RSSI goes below that
 * threshold, it will be declared lost even though it is still reported back in scan results.
 * 
 * After a scan in finished, this class will stop scanning for a third of its scan period, then it will scan again.
 * 
 * Before going to sleep, it will check for any Regions that were not detected in the last scan.. If a EddystoneBeacon fails to report
 * after a defined number of scans, it will be also be declared lost.
 *
 * This class can look for more than one type of EddystoneBeacon.  A 'type' is identified by the UUID found in the transmitted iBeacon
 * advertisement packet.
 *
 * This advertisement information is returned in a 'scanRecord' after a 'startLeScan()'.
 */
public class GenericBeaconDiscoveryProviderImpl extends BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(GenericBeaconDiscoveryProviderImpl.class);

    private boolean isScanning = false;

    // The Eddystone Service UUID, 0xFEAA.
    private static final ParcelUuid EDDYSTONE_SERVICE_UUID =
            ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB");

    private ScanCallback beaconFoundScanRunnable = getBeaconFoundScanRunnable();
    private ScanSettings beaconFoundScanSettings;

    private ScanCallback beaconLostScanRunnable = getBeaconLostScanRunnable();
    private ScanSettings beaconLostScanSettings;

    ArrayList<ScanFilter> scanFilters;

    private BluetoothLeScanner scanner;

    public GenericBeaconDiscoveryProviderImpl(final Context context,
                                              final BusProvider bus,
                                              final BeaconDao beaconDao,
                                              final BeaconProximityHelper beaconProximityHelper) {
        super(context, bus, beaconDao, beaconProximityHelper);

        scanFilters = new ArrayList<>();
        scanFilters.add(new ScanFilter.Builder().setServiceUuid(EDDYSTONE_SERVICE_UUID).build());

        beaconFoundScanSettings =
                new ScanSettings.Builder().
                            setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).
                                 build();
        beaconLostScanSettings =
                new ScanSettings.Builder().
                            setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).
                            setCallbackType(ScanSettings.CALLBACK_TYPE_MATCH_LOST).
                                 build();

        bus.register(this);
    }

    @Override
    public boolean isScanning() {
        return isScanning;
    }

    protected BluetoothLeScanner getBluetoothScanner() {

        if (null == scanner) {
            BluetoothManager btManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            if (btManager != null) {
                BluetoothAdapter btAdapter = btManager.getAdapter();

                scanner = btAdapter.getBluetoothLeScanner();
            }
        }

        return scanner;
    }

    @Override
    protected void onStartBeaconDiscovery() {

        if (null == getBluetoothScanner()) {
            Log.d("Bluetooth not enabled.  Cannot start beacon discovery.");
            stopBeaconDiscovery();
            return;
        }

        if (!checkForFineLocationPermission()) {
            Log.d("FineLocation Permission not granted.  Cannot start beacon discovery.");
            return;
        }

        Log.d("Starting EddystoneBeacon discovery process...");

        try {
            // This is an idempotent operation
            scanner.startScan(scanFilters, beaconFoundScanSettings, beaconFoundScanRunnable);
            scanner.startScan(scanFilters, beaconLostScanSettings, beaconLostScanRunnable);

            isScanning = true;
        } catch (SecurityException ex) {

            isScanning = false;

            // NJD TODO - It seems the startScan is NOT throwing this exception in these methods
            // themselves, but in some background call.. so we never get this!

            Log.d("Permission issues with Beacon Scanning... Waiting to acquire proper permission from user.");
            // Presumably, user-facing activities will eventually resolve this with appropriate
            // user prompt and permission requests...
            stopBeaconDiscovery();
            return;
        }
    }

    @Override
    protected void onStopBeaconDiscovery() {

        Log.d("Stopping EddystoneBeacon discovery ...");

        if (null != scanner) {

            try {
                scanner.stopScan(beaconFoundScanRunnable);
                scanner.stopScan(beaconLostScanRunnable);
            } catch (IllegalStateException ise) {
                // If BT is disabled, the scanner will throw an exception here.
                Log.e("Exception while stopping LE scan.", ise);
            }

            scanner = null;
        }

        isScanning = false;
    }

    protected boolean checkForFineLocationPermission() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    // NJD TODO - if this callback works, we shoudl use it to call
    private ScanCallback getBeaconLostScanRunnable() {
        return new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {

                Log.d("onScanResult(): Lost beacon!");

                ScanRecord scanRecord = result.getScanRecord();
                if (scanRecord == null) {
                    return;
                }

                final BluetoothDevice device = result.getDevice();

                Optional<EddystoneBeacon> eddystoneBeaconOptional = getExistingBeacon(device.getAddress());
                if (eddystoneBeaconOptional.isPresent()) {
                    Log.d("onScanResult(): for previously-found beacon '" + eddystoneBeaconOptional.get() + "'.");
                    processBeaconLost(eddystoneBeaconOptional.get());
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                isScanning = false;
                Log.d("onScanFailed(): ErrorCode: '" + errorCode + "'.");
            }
        };
    }

    private ScanCallback getBeaconFoundScanRunnable() {
        return new ScanCallback() {

            @Override
              public void onScanResult(int callbackType, ScanResult result) {
                ScanRecord scanRecord = result.getScanRecord();
                if (scanRecord == null) {
                    return;
                }

                Log.d("onScanResult(): Beacon Update!");
                isScanning = true;

                final BluetoothDevice device = result.getDevice();
                final int rssi = result.getRssi();

                byte[] serviceData = scanRecord.getServiceData(EDDYSTONE_SERVICE_UUID);

                switch (serviceData[0]) {
                    case EddystoneConstants.UID_FRAME_TYPE:

                        // Tx power should have reasonable values.
                        int txPower = (int) serviceData[1];

                        // The namespace and instance bytes should not be all zeroes.
                        byte[] namespaceBytes = Arrays.copyOfRange(serviceData, 2, 12);
                        String namespaceHexString = ByteUtils.convertBytesToHex(namespaceBytes);

                        byte[] instanceBytes = Arrays.copyOfRange(serviceData, 12, 18);
                        String instanceHexString = ByteUtils.convertBytesToHex(instanceBytes);

                        EddystoneBeacon discoveredEddystoneBeacon = null;

                        Optional<EddystoneBeacon> eddystoneBeaconOptional = getExistingBeacon(device.getAddress());
                        if (eddystoneBeaconOptional.isPresent()) {
                            discoveredEddystoneBeacon = eddystoneBeaconOptional.get();
                        } else {
                            discoveredEddystoneBeacon =
                                    new EddystoneBeacon(device.getAddress(),
                                                        namespaceHexString,
                                                        instanceHexString,
                                                        context);
                        }

                        processDiscoveredBeacon(device, txPower, rssi, discoveredEddystoneBeacon);

                        break;

                    case EddystoneConstants.TLM_FRAME_TYPE:

                        Optional<EddystoneBeacon> eddystoneBeacon = beaconDao.getBeacon(device.getAddress());
                        if (eddystoneBeacon.isPresent()) {
                            processTelemetryPacket(eddystoneBeacon.get(), serviceData);
                        }

                        break;
                    case EddystoneConstants.URL_FRAME_TYPE:
                        // ignore for now
                        break;
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                switch (errorCode) {
                    case SCAN_FAILED_ALREADY_STARTED:
                        Log.d("SCAN_FAILED_ALREADY_STARTED");
                        break;
                    case SCAN_FAILED_APPLICATION_REGISTRATION_FAILED:
                        Log.d("SCAN_FAILED_APPLICATION_REGISTRATION_FAILED");

                        // Our hope is to 'reset' the adapter.. the assumption here is
                        // that we are listening for 'shutting down' bluetooth event
                        // elsewhere and at that point, we will start adapter back up.
                        BluetoothAdapter.getDefaultAdapter().disable();

                        break;
                    case SCAN_FAILED_FEATURE_UNSUPPORTED:
                        Log.d("SCAN_FAILED_FEATURE_UNSUPPORTED");
                        break;
                    case SCAN_FAILED_INTERNAL_ERROR:
                        Log.d("SCAN_FAILED_INTERNAL_ERROR");
                        break;
                    default:
                        Log.d("Scan failed, unknown error code");
                        break;
                }
            }

            private void processDiscoveredBeacon(BluetoothDevice device, int txPower, int rssi, EddystoneBeacon discoveredEddystoneBeacon) {

                // NJD TODO - BS-oversimplistic-math-alert!
                int currentDistance = Math.abs(txPower - rssi);

                discoveredEddystoneBeacon.setCurrentDistance(currentDistance);

                Log.d("EddystoneBeacon detected at distance '" + currentDistance + "', (" + discoveredEddystoneBeacon + "), (rssi='" + rssi + "')!");

                processBeaconFound(discoveredEddystoneBeacon);
            }

            private void processTelemetryPacket(EddystoneBeacon eddystoneBeacon, final byte[] serviceData)  {

                // NJD TODO - need to debounce TLM pakets.. could be LOTS...

                ByteBuffer buf = ByteBuffer.wrap(serviceData);
                buf.get();  // We already know the frame type byte is 0x20.

                // The version should be zero.
                byte version = buf.get();
                Log.d("Telemetry packet version ')" + String.format("0x%02X", version) + "'.");

                // Battery voltage should be sane. Zero is fine if the device is externally powered, but
                // it shouldn't be negative or unreasonably high.
                short voltage = buf.getShort();
                eddystoneBeacon.setBatteryVoltage(voltage);

                // Temp varies a lot with the hardware and the margins appear to be very wide. USB beacons
                // in particular can report quite high temps. Let's at least check they're partially sane.
                byte tempIntegral = buf.get();
                int tempFractional = (buf.get() & 0xff);
                float temperature = tempIntegral + (tempFractional / 256.0f);
                if (temperature != EddystoneConstants.TEMPERATURE_NOT_SUPPORTED) {
                    eddystoneBeacon.setTemperature(temperature);
                }

                processBeaconFound(eddystoneBeacon);
            }
        };
    }

    private static class EddystoneConstants {

        /**
         * Eddystone-UID frame type value.
         */
        static final byte UID_FRAME_TYPE = 0x00;

        /**
         * Eddystone-URL frame type value.
         */
        static final byte URL_FRAME_TYPE = 0x10;

        /**
         * Eddystone-TLM frame type value.
         */
        static final byte TLM_FRAME_TYPE = 0x20;


        // Value indicating temperature not supported. temp[0] == 0x80, temp[1] == 0x00.
        static final float TEMPERATURE_NOT_SUPPORTED = -128.0f;
    }
}
