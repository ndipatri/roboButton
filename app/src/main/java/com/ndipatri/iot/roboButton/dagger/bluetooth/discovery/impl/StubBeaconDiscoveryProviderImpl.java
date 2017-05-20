package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl;

import android.content.Context;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.altbeacon.beacon.Identifier;

import java.util.Timer;
import java.util.TimerTask;

import io.realm.Realm;

public class StubBeaconDiscoveryProviderImpl extends BeaconDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(StubBeaconDiscoveryProviderImpl.class);

    protected Timer timer = new Timer("fakeBeaconEmitter", true);

    boolean isScanning = false;

    public StubBeaconDiscoveryProviderImpl(Context context, BeaconDao beaconDao, BeaconProximityHelper beaconProximityHelper) {
        super(context, beaconDao, beaconProximityHelper);
    }

    @Override
    protected void onStartBeaconDiscovery() {
        this.isScanning = true;
        Log.d("Starting fake beacon emitter ...");
        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                //emitFakeBeacon("E4:4E:8F:23:7C:C2", "000000000034", 1);
                //emitFakeBeacon("E4:4E:8F:23:7C:C3",   "000000000088", 1);
            }
        }, 0, 10000);
    }

    private void emitFakeBeacon(String macAddress, String instanceId, int fakeBeaconDistance) {
        Realm realm = Realm.getDefaultInstance();
        try {

            Identifier fakeBeaconNamespaceId = Identifier.parse(context.getResources().getString(R.string.beaconNamespaceId));
            Identifier fakeBeaconInstanceId = Identifier.parse(instanceId);

            EddystoneBeacon detachedEddystoneBeacon;

            Optional<EddystoneBeacon> eddystoneBeaconOptional = beaconDao.getBeaconById(realm, macAddress);
            if (eddystoneBeaconOptional.isPresent()) {
                detachedEddystoneBeacon = realm.copyFromRealm(eddystoneBeaconOptional.get());
            } else {
                detachedEddystoneBeacon =
                        new EddystoneBeacon(macAddress,
                                fakeBeaconNamespaceId.toHexString().substring(2), // remove leading '0x'
                                fakeBeaconInstanceId.toHexString().substring(2),  // remove leading '0x'
                                context);
            }

            detachedEddystoneBeacon.setCurrentDistance(fakeBeaconDistance);
            Log.d("EddystoneBeacon detected at distance '" + fakeBeaconDistance + "'!");

            detachedEddystoneBeacon.setBatteryVoltage((short)123);
            detachedEddystoneBeacon.setTemperature(72);

            processBeaconFound(detachedEddystoneBeacon);
        } finally {
            realm.close();
        }
    }

    @Override
    protected void onStopBeaconDiscovery() {
        Log.d("Stopping fake beacon emitter ...");
        timer.cancel();
        beaconDao.declareAllLost();
        this.isScanning = false;
    }

    @Override
    public boolean isScanning() {
        return isScanning;
    }
}
