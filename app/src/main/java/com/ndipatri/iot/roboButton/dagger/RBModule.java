package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.BuildConfig;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.utils.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.providers.beacon.impl.BeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.impl.StubBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.impl.StubBluetoothProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.GeoLocatedBeaconScanner;
import com.ndipatri.iot.roboButton.utils.MotionDetector;
import com.ndipatri.iot.roboButton.utils.NotificationGenerator;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

@Module
public class RBModule {

    protected Context context = null;

    public RBModule(Context context) {
        this.context = context;
    }

    @Provides
    @Singleton
    ApplicationWatcher provideActivityWatcher() {
        return new ApplicationWatcher(RBApplication.getInstance());
    }

    @Provides
    @Singleton
    ParticleCloudHelper provideParticleCloudHelper() {
        return new ParticleCloudHelper(context);
    }

    @Provides
    @Singleton
    NotificationGenerator provideNotificationHelper(BeaconDiscoveryProvider beaconDiscoveryProvider) {
        return new NotificationGenerator(context, beaconDiscoveryProvider);
    }

    @Provides
    @Singleton
    BluetoothProvider provideBluetoothProvider() {
        if (isNoBluetoothFlavor()) {
            return new StubBluetoothProviderImpl();
        } else {
            return new BluetoothProviderImpl();
        }
    }

    @Provides
    @Singleton
    MotionDetector provideMotionDetector() {
        return new MotionDetector(context);
    }

    @Provides
    @Singleton
    GeoLocatedBeaconScanner provideGeoLocationHelper() {
        return new GeoLocatedBeaconScanner(context);
    }

    @Provides
    @Singleton
    BeaconDiscoveryProvider provideRegionDiscoveryProvider() {
        if (isNoBluetoothFlavor()) {
            return new StubBeaconDiscoveryProviderImpl(context);
        } else {
            return new BeaconDiscoveryProviderImpl(context);
        }
    }

    @Provides
    BeaconListAdapter provideBeaconListAdapter() {
        return new BeaconListAdapter(context);
    }

    private boolean isNoBluetoothFlavor() {
        return BuildConfig.FLAVOR.equals("stubbedBluetooth");
    }
}
