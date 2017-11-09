package com.ndipatri.iot.roboButton.providers.beacon.impl;

import android.content.Context;

import com.google.common.base.Optional;
import com.ndipatri.iot.googleproximity.GoogleProximity;
import com.ndipatri.iot.googleproximity.utils.BeaconScanHelper;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.altbeacon.beacon.Beacon;
import org.altbeacon.beacon.Identifier;

import io.reactivex.Observer;
import io.reactivex.disposables.Disposable;
import io.realm.Realm;

public class BeaconDiscoveryProviderImpl extends BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(BeaconDiscoveryProviderImpl.class);

    private Context context;

    private boolean isScanning;

    private BeaconDao beaconDao;

    private Disposable nearbyBeaconDisposable;

    public BeaconDiscoveryProviderImpl(Context context, BeaconDao beaconDao) {
        super(context, beaconDao);
        this.context = context;
        this.beaconDao = beaconDao;

        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    protected void onStartBeaconDiscovery() {
        Log.d("Starting beacon discovery...");

        // A beacon with this namespace is, by definition, a roboButton beacon
        String beaconNamespaceId = context.getResources().getString(R.string.beaconNamespaceId);

        GoogleProximity.getInstance().scanForNearbyBeacon(beaconNamespaceId).subscribe(new Observer<BeaconScanHelper.BeaconUpdate>() {
            @Override
            public void onSubscribe(Disposable nearbyBeaconDisposable) {
                Log.d("subscribed.");
                BeaconDiscoveryProviderImpl.this.nearbyBeaconDisposable = nearbyBeaconDisposable;
            }

            @Override
            public void onNext(BeaconScanHelper.BeaconUpdate nearbyBeaconUpdate) {
                Optional<Beacon>  nearbyBeaconOptional = nearbyBeaconUpdate.getBeacon();

                if (nearbyBeaconOptional.isPresent()) {
                    Log.d("Nearby beacon found!");
                    processNearbyBeacon(nearbyBeaconOptional.get());
                } else {
                    Log.d("No more nearby beacons!");
                    beaconDao.declareAllLost();
                }
            }

            @Override
            public void onError(Throwable e) {
                Log.e("Error looking for nearby beacons!", e);
                onStopBeaconDiscovery();
            }

            @Override
            public void onComplete() {
                Log.d("Stopped scanning!");
                onStopBeaconDiscovery();
            }
        });

        isScanning = true;
    }

    @Override
    protected void onStopBeaconDiscovery() {
        Log.d("Stopping AltBeacon discovery...");

        if (null != nearbyBeaconDisposable) {
            nearbyBeaconDisposable.dispose();
        }
        GoogleProximity.getInstance().stopBeaconScanning();

        isScanning = false;
    }

    @Override
    public boolean isScanning() {
        return isScanning;
    }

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
                    detachedEddystoneBeacon.setTemperatureInFahrenheit(tempFahenheit);
                }

                processBeaconFound(detachedEddystoneBeacon);
            } finally {
                realm.close();
            }
        }
    }
}
