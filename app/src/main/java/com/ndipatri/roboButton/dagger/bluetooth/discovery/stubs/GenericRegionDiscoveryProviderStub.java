package com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs;

import android.content.Context;
import android.os.Handler;
import android.os.RemoteException;
import android.util.Log;
import android.widget.Toast;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.RegionDiscoveryProvider;
import com.ndipatri.roboButton.events.RegionFoundEvent;
import com.ndipatri.roboButton.events.RegionLostEvent;
import com.ndipatri.roboButton.events.RegionTelemetryEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;

import javax.inject.Inject;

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


public class GenericRegionDiscoveryProviderStub implements RegionDiscoveryProvider {

    private static final String TAG = GenericRegionDiscoveryProviderStub.class.getCanonicalName();

    private Context context;

    private boolean running = false;

    // If true, will repeat the 'lost-found-lost' cycle... otherwise, will only do once.
    public static final boolean SHOULD_CYCLE = true;

    //private long BEACON_FOUND_INTERVAL = -1; // if '-1', the beacon is always present.
    public static final  long BEACON_FOUND_INTERVAL = 10000; // how long the beacon is found

    public static final long BEACON_LOST_INTERVAL = 10000; // how long the beacon is lost

    public static final long STARTUP_INTERVAL = 1000; // how long the beacon is found first

    private Handler mainThreadHandler = new Handler();

    @Inject
    BusProvider bus;

    public GenericRegionDiscoveryProviderStub(final Context context) {
        
        this.context = context;

        RBApplication.getInstance().getGraph().inject(this);

        bus.register(this);
    }

    // This is a non-blocking call.
    @Override
    public void startRegionDiscovery(final boolean inBackground) {

        running = true;

        Log.d(TAG, "Beginning Beacon Monitoring Process...");

        removeAllCallbacks();
        mainThreadHandler.postDelayed(beaconFoundRunnable, STARTUP_INTERVAL);
    }

    private void removeAllCallbacks() {
        mainThreadHandler.removeCallbacks(beaconFoundRunnable);
        mainThreadHandler.removeCallbacks(beaconLostRunnable);
    }

    @Override
    public void stopRegionDiscovery() throws RemoteException {
        Log.d(TAG, "Stopping eddystoneBeacon discovery ...");

        running = false;
    }

    private Runnable beaconFoundRunnable = new Runnable() {

        @Override
        public void run() {
            if (running) {
                Toast.makeText(context, "Beacon eddystoneBeacon found.", Toast.LENGTH_SHORT).show();
                postRegionFoundEvent(getEddystoneJustRegion());
                postRegionTelemetryEvent(getEddystoneTelemetryRegion());

                // This is test code.. it's meant to be recompiled with value below for various behaviors.
                //noinspection ConstantConditions
                if (BEACON_FOUND_INTERVAL > -1) {
                    removeAllCallbacks();
                    mainThreadHandler.postDelayed(beaconLostRunnable, BEACON_FOUND_INTERVAL);
                }
            }
        }
    };

    private Runnable beaconLostRunnable = new Runnable() {
        @Override
        public void run() {
            if (running) {
                Toast.makeText(context, "Beacon eddystoneBeacon lost.", Toast.LENGTH_SHORT).show();
                postRegionLostEvent(getEddystoneJustRegion());

                removeAllCallbacks();
                if (SHOULD_CYCLE) {
                    mainThreadHandler.postDelayed(beaconFoundRunnable, BEACON_LOST_INTERVAL);
                }
            }
        }
    };

    private EddystoneBeacon getEddystoneJustRegion() {
        EddystoneBeacon eddystoneBeacon = new EddystoneBeacon("aa:bb:cc:dd:ee", "edd1ebeac04e5defa017", "e7c091f6d602");

        return eddystoneBeacon;
    }

    private EddystoneBeacon getEddystoneTelemetryRegion() {
        EddystoneBeacon eddystoneBeacon = new EddystoneBeacon("aa:bb:cc:dd:ee", "edd1ebeac04e5defa017", "e7c091f6d602");
        eddystoneBeacon.setRssi(10);
        eddystoneBeacon.setTxPower(20);
        eddystoneBeacon.setTemperature(75.2f);
        eddystoneBeacon.setBatteryVoltage((short) 3);

        return eddystoneBeacon;
    }

    protected void postRegionFoundEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new RegionFoundEvent(eddystoneBeacon));
            }
        });
    }

    protected void postRegionTelemetryEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new RegionTelemetryEvent(eddystoneBeacon));
            }
        });
    }

    protected void postRegionLostEvent(final EddystoneBeacon eddystoneBeacon) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new RegionLostEvent(eddystoneBeacon));
            }
        });
    }
}
