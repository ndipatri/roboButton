package com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs;

import android.os.Handler;
import android.util.Log;

import com.ndipatri.roboButton.utils.ByteUtils;

import java.util.ArrayList;
import java.util.List;

public class GenericResourceDiscoveryHelper<T> {

    private static final String TAG = GenericResourceDiscoveryHelper.class.getCanonicalName();

    // If true, will repeat the 'lost-found-lost' cycle... otherwise, will only do once.
    private final boolean shouldCycle;
    private final int maxResourceCount;
    private final long resourceFoundDuration;
    private final long resourceLostDuration;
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
                                          long resourceFoundDuration,
                                          long resourceLostDuration,
                                          long startupDuration,
                                          ResourceDiscoveryListener<T> resourceDiscoveryListener) {
        this.shouldCycle = shouldCycle;
        this.maxResourceCount = maxResourceCount;
        this.resourceDiscoveryListener = resourceDiscoveryListener;
        this.resourceFoundDuration = resourceFoundDuration;
        this.resourceLostDuration = resourceLostDuration;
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

        removeAllCallbacks();

        Log.d(TAG, "Beginning Resource Discovery Process...");

        mainThreadHandler.postDelayed(resourceFoundRunnable, startupDuration);
    }

    public void stopResourceDiscovery() {
        scanning = false;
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
                if (nearbyResources.size() < maxResourceCount) {
                    final T foundResource = simulateFoundResource();

                    // Depending on 'SHOULD_CYCLE' we decide if resource will eventually become lost.
                    // This is test code.. it's meant to be recompiled with value below for various behaviors.
                    //noinspection ConstantConditions
                    if (shouldCycle) {
                        Runnable lostRunnable = getResourceLostRunnable(foundResource);
                        mainThreadHandler.postDelayed(lostRunnable, resourceLostDuration * (nearbyResources.size() + 1));
                        lostRunnables.add(lostRunnable);
                    } else {
                        // resource is to remain present indefinitely
                    }

                    // We keep finding new resources until we hit 'MAX_RESOURCE_COUNT'
                    if (nearbyResources.size() < maxResourceCount) {
                        mainThreadHandler.postDelayed(resourceFoundRunnable, resourceLostDuration);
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

                    mainThreadHandler.postDelayed(resourceFoundRunnable, resourceLostDuration);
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
