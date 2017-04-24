package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.BuildConfig;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityAPI;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.AltBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.StubBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.StubBluetoothProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.utils.ApplicationWatcher;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.GeoLocationHelper;
import com.ndipatri.iot.roboButton.utils.LocationHelper;
import com.ndipatri.iot.roboButton.utils.NotificationEngine;
import com.ndipatri.iot.roboButton.utils.MotionDetector;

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
    BeaconProximityAPI provideProximityBeaconProvider() {
        return new BeaconProximityAPI();
    }

    @Provides
    @Singleton
    BeaconProximityHelper provideProximityBeaconHelper(BeaconProximityAPI beaconProximityAPI,
                                                       BeaconDao beaconDao) {
        return new BeaconProximityHelper(beaconProximityAPI, beaconDao, context);
    }

    @Provides
    @Singleton
    ParticleCloudHelper provideParticleCloudHelper(ButtonDao buttonDao, BeaconDao beaconDao) {
        return new ParticleCloudHelper(context, buttonDao, beaconDao);
    }

    @Provides
    @Singleton
    NotificationEngine provideNotificationHelper(ApplicationWatcher applicationWatcher, ButtonDao buttonDao) {
        return new NotificationEngine(context, applicationWatcher, buttonDao);
    }

    @Provides
    @Singleton
    LocationHelper provideLocationHelper() {
        return new LocationHelper();
    }

    @Provides
    @Singleton
    BeaconDao provideBeaconDao() {
        return new BeaconDao();
    }

    @Provides
    @Singleton
    ButtonDao provideButtonDao() {
        return new ButtonDao();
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
    GeoLocationHelper provideGeoLocationHelper(BeaconDao beaconDao) {
        return new GeoLocationHelper(context, beaconDao);
    }

    @Provides
    @Singleton
    BeaconDiscoveryProvider provideRegionDiscoveryProvider(BeaconDao beaconDao, BeaconProximityHelper beaconProximityHelper) {
        if (isNoBluetoothFlavor()) {
            return new StubBeaconDiscoveryProviderImpl(context, beaconDao, beaconProximityHelper);
        } else {
            return new AltBeaconDiscoveryProviderImpl(context, beaconDao, beaconProximityHelper);
        }
    }

    @Provides
    BeaconListAdapter provideBeaconListAdapter(final BeaconDao beaconDao) {

        return new BeaconListAdapter(context, beaconDao);
    }

    private boolean isNoBluetoothFlavor() {
        return BuildConfig.FLAVOR.equals("stubbedBluetooth");
    }
}
