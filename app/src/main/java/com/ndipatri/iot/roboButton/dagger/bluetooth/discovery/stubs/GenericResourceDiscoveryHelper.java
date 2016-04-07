package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs;

import android.os.Handler;
import android.util.Log;

import com.ndipatri.iot.roboButton.utils.ByteUtils;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * This slow
 * @param <T>
 */
public class GenericResourceDiscoveryHelper<T> {

    private static RoboLogger Log = new RoboLogger(GenericResourceDiscoveryHelper.class);

    // If true, will repeat the 'lost-found-lost' cycle... otherwise, will only do once.
    private final boolean shouldCycle;
    private final int maxResourceCount;
    private final long resourceDuration;
    private final long newResourceDiscoverInterval;
    private final long startupDuration;

    private Handler mainThreadHandler = new Handler();

    private List<T> nearbyResources = new ArrayList<>();

    private List<T> resourcePool = new ArrayList<>();

    private List<Runnable> lostRunnables = new ArrayList<>();

    private boolean scanning = false;

    private ResourceDiscoveryListener<T> resourceDiscoveryListener;

    public interface ResourceDiscoveryListener<T> {
        T createResource(final String resourceIdSuffix);
        void processResourceFound(T foundResource);
        void processResourceLost(T foundResource);
    }

    public GenericResourceDiscoveryHelper(boolean shouldCycle,
                                          int maxResourceCount,
                                          long resourceDuration,
                                          long newResourceDiscoverInterval,
                                          long startupDuration,
                                          ResourceDiscoveryListener<T> resourceDiscoveryListener) {
        this.shouldCycle = shouldCycle;
        this.maxResourceCount = maxResourceCount;
        this.resourceDiscoveryListener = resourceDiscoveryListener;
        this.resourceDuration = resourceDuration;
        this.newResourceDiscoverInterval = newResourceDiscoverInterval;
        this.startupDuration = startupDuration;

        fillResourcePool();
    }

    private void fillResourcePool() {
        for (int count=0; count<maxResourceCount; count++) {
            String resourceIdSuffix = ByteUtils.convertBytesToHex(new byte[] {(byte)count});
            resourcePool.add(resourceDiscoveryListener.createResource(resourceIdSuffix));
        }
    }

    public void startResourceDiscovery() {
        scanning = true;

        Log.d("Beginning Resource Discovery Process...");

        mainThreadHandler.postDelayed(resourceFoundRunnable, startupDuration);
    }

    public void stopResourceDiscovery() {
        scanning = false;

        removeAllCallbacks();

        resourcePool.addAll(nearbyResources);
        nearbyResources.clear();
    }

    private void removeAllCallbacks() {
        mainThreadHandler.removeCallbacks(resourceFoundRunnable);
        for (Runnable resourceLostRunnable : lostRunnables) {
            mainThreadHandler.removeCallbacks(resourceLostRunnable);
        }
        lostRunnables.clear();
    }

    private Runnable resourceFoundRunnable = new Runnable() {

        @Override
        public void run() {
            if (scanning) {
                if (!resourcePool.isEmpty()) {
                    final T foundResource = simulateFoundResource();

                    // Depending on 'SHOULD_CYCLE' we decide if resource will eventually become lost.
                    // This is test code.. it's meant to be recompiled with value below for various behaviors.
                    //noinspection ConstantConditions
                    if (shouldCycle) {
                        Runnable lostRunnable = getResourceLostRunnable(foundResource);
                        mainThreadHandler.postDelayed(lostRunnable, resourceDuration);
                        lostRunnables.add(lostRunnable);
                    } else {
                        // resource is to remain present indefinitely
                    }

                    // We keep finding new resources until we run out
                    if (!resourcePool.isEmpty()) {
                        mainThreadHandler.postDelayed(resourceFoundRunnable, newResourceDiscoverInterval);
                    }
                }
            }
        }
    };

    private Runnable getResourceLostRunnable(final T resourceToBecomeLost) {
        return new Runnable() {
            @Override
            public void run() {
                if (scanning) {
                    simulateLostResource(resourceToBecomeLost);

                    // Need to do this in case we were the last outstanding resource and now we check to see
                    // if we discover another
                    mainThreadHandler.postDelayed(resourceFoundRunnable, newResourceDiscoverInterval);
                }
            }
        };
    }

    private T simulateFoundResource() {

        T foundResource = resourcePool.remove(0);
        nearbyResources.add(foundResource);

        // Resource update without telemetry
        resourceDiscoveryListener.processResourceFound(foundResource);

        return foundResource;
    }

    private void simulateLostResource(T resourceToBecomeLost) {

        nearbyResources.remove(resourceToBecomeLost);
        resourcePool.add(resourceToBecomeLost);

        resourceDiscoveryListener.processResourceLost(resourceToBecomeLost);
    }
}
