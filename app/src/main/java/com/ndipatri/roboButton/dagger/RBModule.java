package com.ndipatri.roboButton.dagger;

import android.content.Context;

import com.j256.ormlite.android.apptools.OpenHelperManager;
import com.ndipatri.roboButton.BuildVariant;
import com.ndipatri.roboButton.dagger.annotations.Named;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.GenericBeaconDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.LightBlueButtonDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.BluetoothProviderStub;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.GenericBeaconDiscoveryProviderStub;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.GenericButtonDiscoveryProviderStub;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.database.OrmLiteDatabaseHelper;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProvider;
import com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconProviderImpl;
import com.ndipatri.roboButton.utils.BeaconListAdapter;
import com.ndipatri.roboButton.utils.BusProvider;
import com.ndipatri.roboButton.utils.NotificationHelper;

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
    ProximityBeaconHelper provideProximityBeaconHelper(ProximityBeaconProvider proximityBeaconProvider) {
        if (BuildVariant.useMocks) {
            return mock(ProximityBeaconHelper.class);
        } else {
            return new ProximityBeaconHelper(proximityBeaconProvider);
        }
    }

    @Provides
    @Singleton
    ProximityBeaconProvider provideProximityBeaconProvider() {
        if (BuildVariant.useMocks) {
            return mock(ProximityBeaconProvider.class);
        } else {
            return new ProximityBeaconProviderImpl(context);
        }
    }

    @Provides
    @Singleton
    NotificationHelper provideNotificationHelper() {
        if (BuildVariant.useMocks) {
            return mock(NotificationHelper.class);
        } else {
            return new NotificationHelper(context);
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
        if (BuildVariant.useMocks) {
            return mock(ButtonDao.class);
        } else {
            return new ButtonDao(ormLiteHelper);
        }
    }

    @Provides
    @Singleton
    BeaconDao provideBeaconDao() {
        if (BuildVariant.useMocks) {
            return mock(BeaconDao.class);
        } else {
            return new BeaconDao();
        }
    }

    @Provides
    @Singleton
    com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider provideBluetoothProvider() {
        if (BuildVariant.useMocks) {
            return mock(com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider.class);
        } else
        if (BuildVariant.useStubs) {
            return new BluetoothProviderStub();
        } else {
            return new BluetoothProviderImpl();
        }
    }

    @Provides
    @Singleton
    BeaconDiscoveryProvider provideRegionDiscoveryProvider(BusProvider bus, BeaconDao beaconDao, ProximityBeaconHelper proximityBeaconHelper ) {

        if (BuildVariant.useMocks) {
            return mock(BeaconDiscoveryProvider.class);
        } else
        if (BuildVariant.useStubs) {
            return new GenericBeaconDiscoveryProviderStub(context, bus, beaconDao, proximityBeaconHelper);
        } else {
            return new GenericBeaconDiscoveryProviderImpl(context, bus, beaconDao, proximityBeaconHelper);
        }
    }

    @Provides
    @Singleton
    @Named(LIGHTBLUE_BUTTON)
    ButtonDiscoveryProvider provideLightBlueButtonDiscoveryProvider() {
        if (BuildVariant.useMocks) {
            return mock(ButtonDiscoveryProvider.class);
        } else
        if (BuildVariant.useStubs) {
                return new GenericButtonDiscoveryProviderStub(context, "lightBlue");
        } else {
            return new LightBlueButtonDiscoveryProviderImpl(context);
        }
    }

    @Provides
    BeaconListAdapter provideBeaconListAdapter(final BusProvider busProvider,
                                               final BeaconDao beaconDao,
                                               final ProximityBeaconHelper proximityBeaconHelper) {

        return new BeaconListAdapter(context, busProvider, beaconDao, proximityBeaconHelper);
    }
}
