package com.ndipatri.roboButton.dagger;

import android.content.Context;

import com.ndipatri.roboButton.BuildVariant;
import com.ndipatri.roboButton.dagger.annotations.Named;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.ButtonDiscoveryManager;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.GenericRegionDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.LightBlueButtonDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.PurpleButtonDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.RegionDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.BluetoothProviderStub;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.GenericButtonDiscoveryProviderStub;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.GenericRegionDiscoveryProviderStub;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.utils.BusProvider;
import com.ndipatri.roboButton.utils.NotificationHelper;
import com.ndipatri.roboButton.utils.RegionUtils;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import static org.mockito.Mockito.mock;

@Module
public class RBModule {

    public static final String LIGHTBLUE_BUTTON = "LIGHTBLUE_BUTTON";
    public static final String PURPLE_BUTTON = "PURPLE_BUTTON";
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
    NotificationHelper provideNotificationHelper() {
        if (BuildVariant.useMocks) {
            return mock(NotificationHelper.class);
        } else {
            return new NotificationHelper(context);
        }
    }

    @Provides
    @Singleton
    ButtonDao provideButtonProvider() {
        if (BuildVariant.useMocks) {
            return mock(ButtonDao.class);
        } else {
            return new ButtonDao(context);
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
    RegionDiscoveryProvider provideRegionDiscoveryProvider() {

        if (BuildVariant.useMocks) {
            return mock(RegionDiscoveryProvider.class);
        } else
        if (BuildVariant.useStubs) {
            return new GenericRegionDiscoveryProviderStub(context);
        } else {
            return new GenericRegionDiscoveryProviderImpl(context);
        }
    }

    @Provides
    @Singleton
    ButtonDiscoveryManager provideButtonManager() {
        if (BuildVariant.useMocks) {
            return mock(ButtonDiscoveryManager.class);
        } else {
            return new ButtonDiscoveryManager(context);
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
    @Singleton
    @Named(PURPLE_BUTTON)
    ButtonDiscoveryProvider providePurpleButtonDiscoveryProvider() {
        if (BuildVariant.useMocks) {
            return mock(ButtonDiscoveryProvider.class);
        } else
        if (BuildVariant.useStubs) {
            return new GenericButtonDiscoveryProviderStub(context, "purple");
        } else {
            return new PurpleButtonDiscoveryProviderImpl(context);
        }
    }
}
