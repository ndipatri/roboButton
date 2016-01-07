package com.ndipatri.roboButton.dagger;

import android.content.Context;

import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.activities.AuthenticationActivity;
import com.ndipatri.roboButton.activities.MainActivity;
import com.ndipatri.roboButton.activities.MainActivityInstrumentation;
import com.ndipatri.roboButton.activities.RoboActivity;
import com.ndipatri.roboButton.activities.ViewNearbyBeaconsActivity;
import com.ndipatri.roboButton.dagger.bluetooth.communication.stubs.GenericButtonCommunicatorStub;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.interfaces.ButtonDiscoveryProvider;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.stubs.GenericBeaconDiscoveryProviderStub;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.GenericBeaconDiscoveryProviderImpl;
import com.ndipatri.roboButton.dagger.bluetooth.discovery.impl.LightBlueButtonDiscoveryProviderImpl;
import com.ndipatri.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.roboButton.fragments.ButtonDetailsDialogFragment;
import com.ndipatri.roboButton.fragments.ButtonFragment;
import com.ndipatri.roboButton.receivers.ToggleReceiver;
import com.ndipatri.roboButton.services.MonitoringService;
import com.ndipatri.roboButton.dagger.bluetooth.communication.impl.ButtonCommunicator;
import com.ndipatri.roboButton.utils.BeaconListAdapter;
import com.ndipatri.roboButton.dagger.bluetooth.communication.impl.LightBlueButtonCommunicatorImpl;

import javax.inject.Singleton;

import dagger.Component;

@Singleton
@Component(modules = {RBModule.class})
public interface ObjectGraph {

    void inject(GenericBeaconDiscoveryProviderImpl thingy);
    void inject(GenericBeaconDiscoveryProviderStub thingy);

    void inject(RBApplication thingy);

    void inject(ButtonFragment thingy);

    void inject(ButtonDetailsDialogFragment thingy);
    void inject(BeaconDetailsDialogFragment thingy);
    void inject(ViewNearbyBeaconsActivity thingy);
    void inject(RoboActivity thingy);
    void inject(AuthenticationActivity thingy);

    void inject(BeaconListAdapter thingy);

    void inject(MonitoringService thingy);

    void inject(ButtonCommunicator thingy);

    void inject(MainActivity thingy);

    void inject(BluetoothProviderImpl thingy);

    void inject(ButtonDao thingy);
    void inject(BeaconDao thingy);

    void inject(MainActivityInstrumentation thingy);

    void inject(ButtonDiscoveryProvider thingy);

    void inject(BeaconDiscoveryProvider thingy);


    void inject(ToggleReceiver thingy);

    void inject(LightBlueButtonCommunicatorImpl thingy);
    void inject(GenericButtonCommunicatorStub thingy);

    public final static class Initializer {
        public static ObjectGraph init(Context context) {
            return DaggerObjectGraph.builder().rBModule(new RBModule(context)).build();
        }
    }
}
