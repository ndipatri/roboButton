package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.activities.RoboBaseActivity;
import com.ndipatri.iot.roboButton.activities.ViewNearbyBeaconsActivity;
import com.ndipatri.iot.roboButton.providers.beacon.impl.BeaconDiscoveryProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.impl.BluetoothProviderImpl;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.BeaconStatusFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonDetailsDialogFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonFragment;
import com.ndipatri.iot.roboButton.fragments.ButtonsFragment;
import com.ndipatri.iot.roboButton.fragments.GeoMapFragment;
import com.ndipatri.iot.roboButton.services.LocationUpdateReceiver;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.BeaconListAdapter;
import com.ndipatri.iot.roboButton.utils.NotificationGenerator;

import javax.inject.Singleton;

import dagger.Component;

@Singleton
@Component(modules = {RBModule.class})
public interface ObjectGraph {

    void inject(BeaconDiscoveryProviderImpl thingy);

    void inject(RBApplication thingy);

    void inject(ButtonsFragment thingy);
    void inject(BeaconStatusFragment thingy);
    void inject(ButtonFragment thingy);
    void inject(GeoMapFragment thingy);

    void inject(ButtonDetailsDialogFragment thingy);
    void inject(BeaconDetailsDialogFragment thingy);
    void inject(ViewNearbyBeaconsActivity thingy);
    void inject(RoboBaseActivity thingy);

    void inject(BeaconListAdapter thingy);

    void inject(SystemStateService thingy);

    void inject(MainActivity thingy);

    void inject(BluetoothProviderImpl thingy);

    void inject(BeaconDao thingy);

    void inject(BeaconDiscoveryProvider thingy);

    void inject(NotificationGenerator thingy);

    void inject(LocationUpdateReceiver thingy);

    final class Initializer {
        public static ObjectGraph init(Context context) {
            return DaggerObjectGraph.builder().rBModule(new RBModule(context)).build();
        }
    }
}
