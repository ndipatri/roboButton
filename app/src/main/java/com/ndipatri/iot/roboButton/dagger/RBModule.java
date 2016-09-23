package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.j256.ormlite.android.apptools.OpenHelperManager;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.annotations.Named;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.GenericBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.LightBlueButtonDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs.BluetoothProviderStub;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs.GenericBeaconDiscoveryProviderStub;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.stubs.GenericButtonDiscoveryProviderStub;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.database.OrmLiteDatabaseHelper;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconProvider;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.LocationHelper;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.stillness.StillnessDetector;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import static org.mockito.Mockito.mock;

@Module
public class RBModule {

    public static final String LIGHTBLUE_BUTTON = "LIGHTBLUE_BUTTON";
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
    ProximityBeaconHelper provideProximityBeaconHelper(ProximityBeaconProvider proximityBeaconProvider,
                                                       BusProvider bus,
                                                       ButtonDao buttonDao,
                                                       BeaconDao beaconDao) {
        if (RBApplication.isFlavorMocks()) {
            return mock(ProximityBeaconHelper.class);
        } else {
            return new ProximityBeaconHelper(proximityBeaconProvider, bus, buttonDao, beaconDao, context);
        }
    }

    @Provides
    @Singleton
    ProximityBeaconProvider provideProximityBeaconProvider() {
        if (RBApplication.isFlavorMocks()) {
            return mock(ProximityBeaconProvider.class);
        } else {
            return new ProximityBeaconProvider();
        }
    }

    @Provides
    @Singleton
    NotificationHelper provideNotificationHelper() {
        if (RBApplication.isFlavorMocks()) {
            return mock(NotificationHelper.class);
        } else {
            return new NotificationHelper(context);
        }
    }

    @Provides
    @Singleton
    LocationHelper provideLocationHelper(BusProvider bus) {
        if (RBApplication.isFlavorMocks()) {
            return mock(LocationHelper.class);
        } else {
            return new LocationHelper(bus);
        }
    }

    @Provides
    @Singleton
    public OrmLiteDatabaseHelper getOrmLiteHelper() {
        return OpenHelperManager.getHelper(context, OrmLiteDatabaseHelper.class);
    }

    @Provides
    @Singleton
    ButtonDao provideButtonDao(OrmLiteDatabaseHelper ormLiteHelper) {
        if (RBApplication.isFlavorMocks()) {
            return mock(ButtonDao.class);
        } else {
            return new ButtonDao(ormLiteHelper);
        }
    }

    @Provides
    @Singleton
    BeaconDao provideBeaconDao() {
        if (RBApplication.isFlavorMocks()) {
            return mock(BeaconDao.class);
        } else {
            return new BeaconDao();
        }
    }

    @Provides
    @Singleton
    com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider provideBluetoothProvider() {
        if (RBApplication.isFlavorMocks()) {
            return mock(com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider.class);
        } else
        if (RBApplication.isFlavorStubs()) {
            return new BluetoothProviderStub();
        } else {
            return new BluetoothProviderImpl();
        }
    }

    @Provides
    @Singleton
    StillnessDetector provideStillnessDetector(BusProvider bus) {
        return new StillnessDetector(bus, context);
    }

    @Provides
    @Singleton
    BeaconDiscoveryProvider provideRegionDiscoveryProvider(BusProvider bus, BeaconDao beaconDao, ProximityBeaconHelper proximityBeaconHelper ) {

        if (RBApplication.isFlavorMocks()) {
            return mock(BeaconDiscoveryProvider.class);
        } else
        if (RBApplication.isFlavorStubs()) {
            return new GenericBeaconDiscoveryProviderStub(context, bus, beaconDao, proximityBeaconHelper);
        } else {
            return new GenericBeaconDiscoveryProviderImpl(context, bus, beaconDao, proximityBeaconHelper);
        }
    }

    @Provides
    @Singleton
    @Named(LIGHTBLUE_BUTTON)
    ButtonDiscoveryProvider provideLightBlueButtonDiscoveryProvider(ButtonDao buttonDao) {
        if (RBApplication.isFlavorMocks()) {
            return mock(ButtonDiscoveryProvider.class);
        } else
        if (RBApplication.isFlavorStubs()) {
                return new GenericButtonDiscoveryProviderStub(context);
        } else {
            return new LightBlueButtonDiscoveryProviderImpl(context, buttonDao);
        }
    }

    @Provides
    BeaconListAdapter provideBeaconListAdapter(final BusProvider busProvider,
                                               final BeaconDao beaconDao) {

        return new BeaconListAdapter(context, busProvider, beaconDao);
    }
}
