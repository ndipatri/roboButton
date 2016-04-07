package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

import android.content.Context;
import android.util.Log;

import com.ndipatri.iot.roboButton.dagger.bluetooth.communication.stubs.GenericButtonCommunicatorStub;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

// NJD TODO - What isn't explored here is the potential for a Button to go lost before a Beacon does... we need to do that.


public class GenericButtonDiscoveryProviderStub extends ButtonDiscoveryProvider implements GenericResourceDiscoveryHelper.ResourceDiscoveryListener<String>  {

    private static RoboLogger Log = new RoboLogger(GenericButtonDiscoveryProviderStub.class);

    // For now, the button never goes lost
    private static final boolean SHOULD_CYCLE = false;
    private static final int MAX_RESOURCE_COUNT = 2;
    private static final long RESOURCE_DURATION = 10000; // for how long the resource is found
    private static final long NEW_RESOURCE_DISCOVER_INTERVAL = 1000; // how long the resource is lost
    private static final long STARTUP_DURATION = 1000; // how long the resource is found first

    private static final String BUTTON_NAME_PREFIX = "testButton";

    GenericResourceDiscoveryHelper<String> discoveryHelper;

    public GenericButtonDiscoveryProviderStub(final Context context) {
        super(context);

        discoveryHelper =
                new GenericResourceDiscoveryHelper<String>(SHOULD_CYCLE,
                        MAX_RESOURCE_COUNT,
                        RESOURCE_DURATION,
                        NEW_RESOURCE_DISCOVER_INTERVAL,
                        STARTUP_DURATION,
                        this); // listener
    }

    @Override
    public synchronized void _startButtonDiscovery() {
        Log.d("Beginning '" + BUTTON_NAME_PREFIX + "' Button Monitoring Process...");
        discoveryHelper.startResourceDiscovery();
    }

    @Override
    public synchronized void _stopButtonDiscovery() {
        Log.d("Stopping '" + BUTTON_NAME_PREFIX + "' Button Monitoring Process...");
        discoveryHelper.stopResourceDiscovery();
    }

    @Override
    public String createResource(String resourceIdSuffix) {
        return new String(BUTTON_NAME_PREFIX + resourceIdSuffix);
    }

    @Override
    public void processResourceFound(String foundResource) {
        new GenericButtonCommunicatorStub(context, null, foundResource);
    }

    @Override
    public void processResourceLost(String foundResource) {}
}
