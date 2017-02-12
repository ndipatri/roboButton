package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.AuthenticationActivity;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.activities.RoboBaseActivity;
import com.ndipatri.iot.roboButton.activities.ViewNearbyBeaconsActivity;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.AltBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.impl.GenericBeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonFragment;
import com.ndipatri.iot.roboButton.fragments.StillnessTuningDialogFragment;
import com.ndipatri.iot.roboButton.receivers.BluetoothStateChangeReceiver;
import com.ndipatri.iot.roboButton.receivers.EnableReceiver;
import com.ndipatri.iot.roboButton.receivers.ToggleReceiver;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.NotificationEngine;

import javax.inject.Singleton;

import dagger.Component;

@Singleton
@Component(modules = {RBModule.class})
public interface ObjectGraph {

    void inject(GenericBeaconDiscoveryProviderImpl thingy);
    void inject(AltBeaconDiscoveryProviderImpl thingy);

    void inject(RBApplication thingy);

    void inject(ButtonFragment thingy);

    void inject(StillnessTuningDialogFragment thingy);
    void inject(ButtonDetailsDialogFragment thingy);
    void inject(BeaconDetailsDialogFragment thingy);
    void inject(ViewNearbyBeaconsActivity thingy);
    void inject(RoboBaseActivity thingy);
    void inject(AuthenticationActivity thingy);

    void inject(BeaconListAdapter thingy);

    void inject(SystemStateService thingy);

    void inject(MainActivity thingy);

    void inject(BluetoothProviderImpl thingy);

    void inject(BeaconDao thingy);

    void inject(BeaconDiscoveryProvider thingy);

    void inject(NotificationEngine thingy);
    void inject(ToggleReceiver thingy);
    void inject(EnableReceiver thingy);
    void inject(BluetoothStateChangeReceiver thingy);

    final class Initializer {
        public static ObjectGraph init(Context context) {
            return DaggerObjectGraph.builder().rBModule(new RBModule(context)).build();
        }
    }
}
