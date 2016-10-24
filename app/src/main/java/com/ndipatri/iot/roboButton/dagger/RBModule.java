package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.GenericBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityHelper;
import com.ndipatri.iot.roboButton.apis.eddystone.google.BeaconProximityAPI;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.LocationHelper;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;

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
    BusProvider provideBus() {
        return new BusProvider();
    }

    @Provides
    @Singleton
    BeaconProximityAPI provideProximityBeaconProvider() {
        return new BeaconProximityAPI();
    }

    @Provides
    @Singleton
    BeaconProximityHelper provideProximityBeaconHelper(BeaconProximityAPI beaconProximityAPI,
                                                       BusProvider bus,
                                                       BeaconDao beaconDao) {
            return new BeaconProximityHelper(beaconProximityAPI, bus, beaconDao, context);
    }

    @Provides
    @Singleton
    ParticleCloudHelper provideParticleCloudHelper(BusProvider bus,
                                                   BeaconDao beaconDao,
                                                   ButtonDao buttonDao) {
            return new ParticleCloudHelper(bus, beaconDao, buttonDao, context);
    }

    @Provides
    @Singleton
    NotificationHelper provideNotificationHelper() {
            return new NotificationHelper(context);
    }

    @Provides
    @Singleton
    LocationHelper provideLocationHelper(BusProvider bus) {
            return new LocationHelper(bus);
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
    com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider provideBluetoothProvider() {
            return new BluetoothProviderImpl();
    }

    @Provides
    @Singleton
    StillnessDetector provideStillnessDetector(BusProvider bus) {
        return new StillnessDetector(bus, context);
    }

    @Provides
    @Singleton
    BeaconDiscoveryProvider provideRegionDiscoveryProvider(BusProvider bus, BeaconDao beaconDao, BeaconProximityHelper beaconProximityHelper) {
            return new GenericBeaconDiscoveryProviderImpl(context, bus, beaconDao, beaconProximityHelper);
    }

    @Provides
    BeaconListAdapter provideBeaconListAdapter(final BusProvider busProvider,
                                               final BeaconDao beaconDao) {

        return new BeaconListAdapter(context, busProvider, beaconDao);
    }
}
