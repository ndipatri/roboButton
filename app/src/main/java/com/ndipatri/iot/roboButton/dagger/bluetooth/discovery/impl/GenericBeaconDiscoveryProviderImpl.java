package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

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
import android.os.Handler;
import android.os.ParcelUuid;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BluetoothDisabledEvent;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.ByteUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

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

    // The Eddystone Service UUID, 0xFEAA.
    private static final ParcelUuid EDDYSTONE_SERVICE_UUID =
            ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB");

    private BluetoothAdapter mBluetoothAdapter;

    // This is a 'constant of sensitivity' that is used to determine if the path loss is minimal
    // to consider a beacon in range.
    private int DEFAULT_BEACON_RANGE = 40;

    // If we've heard from a EddystoneBeacon and then stop hearing from the EddystoneBeacon (which isn't the same as INFERIOR RSSI),
    // this is the number of scan periods we wait before declaring the EddystoneBeacon 'lost'.
    private int beaconLostScanIntervals = 2;
    
    // This is how long we allow BLE to scan before resting.
    private int beaconScanIntervalMillis = 5000;
    private int beaconScanDutyCycePercent = 95;

    // This is how many consecutive 'INFERIOR' RSSI measurements we need before declaring the eddystoneBeacon lost.
    private int beaconInferiorRSSICountThreshold = 2;

    private ScanCallback scanRunnable = getScanRunnable();

    ArrayList<ScanFilter> scanFilters;

    private BluetoothLeScanner scanner;

    private final ScanSettings scanSettings;

    /**
     * Key: Found EddystoneBeacon
     * Object:  Number of scans for which this eddystoneBeacon was not found.
     * 
     * The idea is, when a EddystoneBeacon is first put in this map, it is 'Found'.  If a EddystoneBeacon's RSSI too low,
     * it is removed from this map..  If, however, the EddystoneBeacon just disappears (e.g. doesn't come back in a scan),
     * then we will eventually assume it's 'Lost', but only after it hasn't been found for a number of scan periods.
     */
    Map<EddystoneBeacon, MutableInteger> regionToLostMetricMap = new HashMap<>();

    public GenericBeaconDiscoveryProviderImpl(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        super(context, bus, beaconDao, proximityBeaconHelper);

        scanFilters = new ArrayList<>();
        scanFilters.add(new ScanFilter.Builder().setServiceUuid(EDDYSTONE_SERVICE_UUID).build());

        // An aggressive scan for nearby devices that reports immediately... With this scan type, we only run to scan
        // for a short period of time..
        scanSettings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setReportDelay(0).build();
    }

    @Override
    protected void onStartBeaconDiscovery() {

        Log.d("Starting EddystoneBeacon discovery process...");

        getBluetoothScanner();

        //Check to see if the device supports Bluetooth and that it's turned on
        if (checkForBluetoothScanner()) {

            // This is an idempotent operation
            scanner.startScan(scanFilters, scanSettings, scanRunnable);

            // We should not let scan run indefinitely as it consumes POWER!
            new Handler().postDelayed(scanTimeoutRunnable, beaconScanIntervalMillis);
        } else {
            stopBeaconDiscovery();
        }
    }

    protected void getBluetoothScanner() {
        BluetoothManager mBluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (mBluetoothManager != null) {
            mBluetoothAdapter = mBluetoothManager.getAdapter();
        } else {
            bus.post(new BluetoothDisabledEvent());
        }

        scanner = mBluetoothAdapter.getBluetoothLeScanner();
    }

    @Override
    protected void onStopBeaconDiscovery() {

        Log.d("Stopping EddystoneBeacon discovery ...");

        if (checkForBluetoothScanner()) {
            scanner.stopScan(scanRunnable);
        }
    }

    protected boolean checkForBluetoothScanner() {
        boolean btEnabled = scanner != null && mBluetoothAdapter != null && mBluetoothAdapter.isEnabled();

        if (!btEnabled) {
            bus.post(new BluetoothDisabledEvent());
        }

        return btEnabled;
    }

    private Runnable scanTimeoutRunnable = new Runnable() {
        @Override
        public void run() {

            if (scanning) {

                stopBeaconDiscovery();

                // When a beacon is detected, its 'LostMetric' gets removed.  Otherwise, at the end of a scan
                // period, all previously detected beacons get their metric increased by '1'.
                // This is how we detect Regions that are just lost and do no necessarily degrade w.r.t RSSI over time.
                Iterator<EddystoneBeacon> lostRegionIterator = regionToLostMetricMap.keySet().iterator();
                while (lostRegionIterator.hasNext()) {
                    EddystoneBeacon lostEddystoneBeacon = lostRegionIterator.next();
                    MutableInteger lostMetric = regionToLostMetricMap.get(lostEddystoneBeacon);

                    if (lostMetric.value >= beaconLostScanIntervals) {
                        Log.d("Rejecting stale beacon '" + lostEddystoneBeacon + ".");
                        processBeaconLost(lostEddystoneBeacon);
                        lostRegionIterator.remove();
                    } else {
                        lostMetric.value += 1;
                        Log.d("Incrementing 'LostMetric' to '" + lostMetric.value + "' for beacon '" + lostEddystoneBeacon + ".");
                    }
                }

                new Handler().postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        startBeaconDiscovery(inBackground);
                    }
                }, getBeaconScanRestPeriod());
            }
        }
    };

    private ScanCallback getScanRunnable() {
        return new ScanCallback() {

            Map<BluetoothDevice, MutableInteger> successiveInferiorRSSICountMap = new HashMap<BluetoothDevice, MutableInteger>();

            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                ScanRecord scanRecord = result.getScanRecord();
                if (scanRecord == null) {
                    return;
                }

                final BluetoothDevice device = result.getDevice();
                final int receivedSignalStrength = result.getRssi();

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
                            discoveredEddystoneBeacon = new EddystoneBeacon(device.getAddress(), namespaceHexString, instanceHexString);
                        }

                        discoveredEddystoneBeacon.setRssi(receivedSignalStrength);
                        discoveredEddystoneBeacon.setTxPower(txPower);

                        int beaconRange = DEFAULT_BEACON_RANGE;
                        if (discoveredEddystoneBeacon.getRange().isPresent()) {
                            beaconRange = discoveredEddystoneBeacon.getRange().get();
                        }

                        processRegionRSSI(device, receivedSignalStrength, beaconRange, discoveredEddystoneBeacon);

                        break;

                    case EddystoneConstants.TLM_FRAME_TYPE:

                        Optional<EddystoneBeacon> eddystoneBeacon = beaconDao.getNearbyBeacon(device.getAddress());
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

            private void processRegionRSSI(BluetoothDevice device, int receivedSignalStrength, int beaconRange, EddystoneBeacon discoveredEddystoneBeacon) {

                int txPower = discoveredEddystoneBeacon.getTxPower();
                int signalLossDB = Math.abs(txPower - receivedSignalStrength);

                Log.d("EddystoneBeacon with Power Loss '" + signalLossDB + "', (" + discoveredEddystoneBeacon + ")'!");

                if (signalLossDB < beaconRange) {
                    Log.d("EddystoneBeacon is NEARBY!");
                    processBeaconFound(discoveredEddystoneBeacon);

                    successiveInferiorRSSICountMap.put(device, new MutableInteger(0)); // reset low pass filter for this device
                    regionToLostMetricMap.put(discoveredEddystoneBeacon, new MutableInteger(0)); // reset the 'LostMetric' value back to 0.
                } else {
                    Log.d("EddystoneBeacon is LOST!");

                    MutableInteger inferiorRSSIInteger = successiveInferiorRSSICountMap.get(device);
                    if (inferiorRSSIInteger == null) {
                        inferiorRSSIInteger = new MutableInteger(0);
                        successiveInferiorRSSICountMap.put(device, inferiorRSSIInteger);
                    }
                    inferiorRSSIInteger.value += 1;

                    // This is an attempt to 'low pass filter' the RSSI measurements as at times they can be
                    // spurious.
                    if (inferiorRSSIInteger.value >= beaconInferiorRSSICountThreshold) {
                        successiveInferiorRSSICountMap.remove(device);
                        processBeaconLost(discoveredEddystoneBeacon);
                        regionToLostMetricMap.remove(discoveredEddystoneBeacon);
                    }
                }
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

    private class MutableInteger {
        Integer value;
        
        public MutableInteger(Integer value) {
            this.value = value;
        }
        
    }

    protected int getBeaconScanRestPeriod() {
        return inBackground ? beaconScanIntervalMillis*(1-beaconScanDutyCycePercent/100)  : 0;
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
