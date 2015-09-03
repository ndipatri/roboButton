package com.ndipatri.roboButton.dagger.bluetooth.discovery.impl;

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
import android.os.RemoteException;
import android.util.Log;

import com.ndipatri.roboButton.R;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.RegionDiscoveryProvider;
import com.ndipatri.roboButton.events.RegionFoundEvent;
import com.ndipatri.roboButton.events.RegionLostEvent;
import com.ndipatri.roboButton.events.RegionTelemetryEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import javax.inject.Inject;

/**
 * When 'startRegionDiscovery()' is called, this class will perform a scan for a defined period of time looking for Regions.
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
 * This advertisement information is returned in a 'scanRecord' after a 'startLeScan()'.  Parsing this scanRecord for
 * various Regions can require a different 'offset' from the beginning to find the UUID.  THis offset must also be passed
 * in when constructing this provider.
 */
public class GenericRegionDiscoveryProviderImpl implements RegionDiscoveryProvider {

    private static final String TAG = GenericRegionDiscoveryProviderImpl.class.getCanonicalName();

    final static char[] HEX_ARRAY = "0123456789ABCDEF".toCharArray();

    // The Eddystone Service UUID, 0xFEAA.
    private static final ParcelUuid EDDYSTONE_SERVICE_UUID =
            ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB");

    private BluetoothAdapter mBluetoothAdapter;

    private int beaconDetectionThresholdDbms = -1;
    
    // If we've heard from a EddystoneBeacon and then stop hearing from the EddystoneBeacon (which isn't the same as INFERIOR RSSI),
    // this is the number of scan periods we wait before declaring the EddystoneBeacon 'lost'.
    private int beaconLostScanIntervals = 0;
    
    // This is how long we allow BLE to scan before resting.
    private int beaconScanIntervalMillis;
    private int beaconScanDutyCycePercent;

    // This is how many consecutive 'INFERIOR' RSSI measurements we need before declaring the eddystoneBeacon lost.
    private int beaconInferiorRSSICountThreshold;
    
    private boolean scanning = false;
    
    private boolean inBackground = false;
    
    private Context context;

    private ScanCallback scanRunnable = getScanRunnable();

    ArrayList<ScanFilter> scanFilters;

    private BluetoothLeScanner scanner;

    private final ScanSettings scanSettings;

    private HashMap<String, EddystoneBeacon> foundRegionCache = new HashMap<>();

    @Inject
    BusProvider bus;

    /**
     * Key: Found EddystoneBeacon
     * Object:  Number of scans for which this eddystoneBeacon was not found.
     * 
     * The idea is, when a EddystoneBeacon is first put in this map, it is 'Found'.  If a EddystoneBeacon's RSSI too low,
     * it is removed from this map..  If, however, the EddystoneBeacon just disappears (e.g. doesn't come back in a scan),
     * then we will eventually assume it's 'Lost', but only after it hasn't been found for a number of scan periods.
     */
    Map<EddystoneBeacon, MutableInteger> regionToLostMetricMap = new HashMap<>();

    public GenericRegionDiscoveryProviderImpl(final Context context) {
        
        this.context = context;

        RBApplication.getInstance().getGraph().inject(this);

        BluetoothManager mBluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (mBluetoothManager != null) {
            mBluetoothAdapter = mBluetoothManager.getAdapter();
        }
        scanner = mBluetoothAdapter.getBluetoothLeScanner();

        beaconDetectionThresholdDbms = context.getResources().getInteger(R.integer.beacon_detection_threshold);
        beaconLostScanIntervals = context.getResources().getInteger(R.integer.beacon_lost_scan_intervals);
        beaconInferiorRSSICountThreshold = context.getResources().getInteger(R.integer.beacon_inferior_rssi_count_threshold);
        beaconScanIntervalMillis = context.getResources().getInteger(R.integer.beacon_scan_interval_millis);
        beaconScanDutyCycePercent = context.getResources().getInteger(R.integer.beacon_scan_duty_cyce_percent);

        bus.register(this);

        scanFilters = new ArrayList<>();
        scanFilters.add(new ScanFilter.Builder().setServiceUuid(EDDYSTONE_SERVICE_UUID).build());

        // An aggressive scan for nearby devices that reports immediately... With this scan type, we only run to scan
        // for a short period of time..
        scanSettings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setReportDelay(0).build();
    }

    // This is a non-blocking call.
    @Override
    public void startRegionDiscovery(final boolean inBackground) {
        this.inBackground = inBackground;

        foundRegionCache.clear();
        startRegionDiscovery();
    }

    protected void startRegionDiscovery() {
        
        Log.d(TAG, "Starting eddystoneBeacon discovery process...");
        
        if (scanning) {
            // make this request idempotent
            return;
        }
        scanning = true;

        //Check to see if the device supports Bluetooth and that it's turned on
        if (mBluetoothAdapter != null && mBluetoothAdapter.isEnabled()) {

            // This is an idempotent operation
            scanner.startScan(scanFilters, scanSettings, scanRunnable);

            // We should not let scan run indefinitely as it consumes POWER!
            new Handler().postDelayed(scanTimeoutRunnable, beaconScanIntervalMillis);
        } else {
            scanning = false;
        }
    }

    @Override
    public void stopRegionDiscovery() throws RemoteException {
        Log.d(TAG, "Stopping eddystoneBeacon discovery ...");
        
        scanning = false;
        foundRegionCache.clear();

        //Check to see if the device supports Bluetooth and that it's turned on
        if (scanner != null) {
            scanner.stopScan(scanRunnable);
        }
    }

    private Runnable scanTimeoutRunnable = new Runnable() {
        @Override
        public void run() {

            if (scanning) {

                try {
                    stopRegionDiscovery();
                } catch (RemoteException e) {
                    Log.e(TAG, "Exception while stopping discovery.", e);
                }

                // All nearby Regions that still exist at the end of a scan get a 'LostMetric' value of '1'.  Presumably,
                // if the EddystoneBeacon is still present, it will get reset to '0' at the next scan.  If not, it will be
                // incremented to '2' at the end of the next scan.  This is how we detect Regions that are just lost
                // and do no necessarily degrade w.r.t RSSI over time.
                Iterator<EddystoneBeacon> lostRegionIterator = regionToLostMetricMap.keySet().iterator();
                while (lostRegionIterator.hasNext()) {
                    EddystoneBeacon lostEddystoneBeacon = lostRegionIterator.next();
                    MutableInteger lostMetric = regionToLostMetricMap.get(lostEddystoneBeacon);

                    if (lostMetric.value >= beaconLostScanIntervals) {
                        processRegionLost(lostEddystoneBeacon);
                        lostRegionIterator.remove();
                    } else {
                        lostMetric.value += 1;
                    }
                }

                new Handler().postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        startRegionDiscovery();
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
                        String namespaceHexString = convertBytesToHex(namespaceBytes);

                        byte[] instanceBytes = Arrays.copyOfRange(serviceData, 12, 18);
                        String instanceHexString = convertBytesToHex(instanceBytes);

                        EddystoneBeacon discoveredEddystoneBeacon = new EddystoneBeacon(device.getAddress(), namespaceHexString, instanceHexString);

                        discoveredEddystoneBeacon.setRssi(receivedSignalStrength);
                        discoveredEddystoneBeacon.setTxPower(txPower);

                        processRegionRSSI(device, receivedSignalStrength, discoveredEddystoneBeacon);

                        break;

                    case EddystoneConstants.TLM_FRAME_TYPE:

                        EddystoneBeacon eddystoneBeacon = foundRegionCache.get(device.getAddress());
                        if (eddystoneBeacon != null) {
                            processTelemetryPacket(eddystoneBeacon, serviceData);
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
                        Log.d(TAG, "SCAN_FAILED_ALREADY_STARTED");
                        break;
                    case SCAN_FAILED_APPLICATION_REGISTRATION_FAILED:
                        Log.d(TAG, "SCAN_FAILED_APPLICATION_REGISTRATION_FAILED");
                        break;
                    case SCAN_FAILED_FEATURE_UNSUPPORTED:
                        Log.d(TAG, "SCAN_FAILED_FEATURE_UNSUPPORTED");
                        break;
                    case SCAN_FAILED_INTERNAL_ERROR:
                        Log.d(TAG, "SCAN_FAILED_INTERNAL_ERROR");
                        break;
                    default:
                        Log.d(TAG, "Scan failed, unknown error code");
                        break;
                }
            }

            private void processRegionRSSI(BluetoothDevice device, int receivedSignalStrength, EddystoneBeacon discoveredEddystoneBeacon) {
                if (receivedSignalStrength > beaconDetectionThresholdDbms) {
                    Log.d(TAG, "EddystoneBeacon with ACCEPTABLE RSSI '" + receivedSignalStrength + "' (" + discoveredEddystoneBeacon + "'!");
                    processRegionFound(discoveredEddystoneBeacon);

                    successiveInferiorRSSICountMap.put(device, new MutableInteger(0)); // reset low pass filter for this device
                    regionToLostMetricMap.put(discoveredEddystoneBeacon, new MutableInteger(0)); // reset the 'LostMetric' value back to 0.
                } else {
                    Log.d(TAG, "EddystoneBeacon with INFERIOR RSSI '" + receivedSignalStrength + "' (" + discoveredEddystoneBeacon + "'!");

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
                        processRegionLost(discoveredEddystoneBeacon);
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
                Log.d(TAG, "Telemetry packet version ')" + String.format("0x%02X", version) + "'.");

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

                postRegionTelemetryEvent(eddystoneBeacon);
            }
        };
    }

    private static String convertBytesToHex(byte[] bytes) {
        char[] hex = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hex[i * 2] = HEX_ARRAY[v >>> 4];
            hex[i * 2 + 1] = HEX_ARRAY[v & 0x0F];
        }

        return new String(hex);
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


    protected void processRegionFound(final EddystoneBeacon eddystoneBeacon) {
        foundRegionCache.put(eddystoneBeacon.getHardwareAddress(), eddystoneBeacon);
        postRegionFoundEvent(eddystoneBeacon);
    }
    
    protected void postRegionFoundEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Log.d(TAG, "EddystoneBeacon Found");
                bus.post(new RegionFoundEvent(eddystoneBeacon));
            }
        });
    }

    protected void postRegionTelemetryEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Log.d(TAG, "EddystoneBeacon Telemetry Found");
                bus.post(new RegionTelemetryEvent(eddystoneBeacon));
            }
        });
    }

    protected void processRegionLost(final EddystoneBeacon eddystoneBeacon) {
        foundRegionCache.remove(eddystoneBeacon.getHardwareAddress());
        postRegionLostEvent(eddystoneBeacon);
    }

    protected void postRegionLostEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Log.d(TAG, "EddystoneBeacon Lost");
                bus.post(new RegionLostEvent(eddystoneBeacon));
            }
        });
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
