package com.ndipatri.iot.roboButton.dagger.daos;


import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import io.realm.Realm;
import io.realm.RealmQuery;
import io.realm.RealmResults;

public class ButtonQueries {

    public static RealmResults<Button> getAllConnectedButtonsForBeacon(Realm realm, EddystoneBeacon nearbyBeacon) {

        RealmQuery<Button> buttonQuery = realm.where(Button.class).notEqualTo("state", ButtonState.offline.name());

        Beacon apiBeacon = null;
        if (null != nearbyBeacon) {
            apiBeacon = new Beacon(nearbyBeacon);
            buttonQuery.equalTo("associatedBeaconId", apiBeacon.getBeaconName());
        }

        return buttonQuery.findAll();
    }

    public static RealmResults<Button> getAllButtonsInPendingState(Realm realm) {

        RealmQuery<Button> buttonQuery = realm.where(Button.class)
                                .equalTo("state", ButtonState.off_pending.name())
                                .or()
                                .equalTo("state", ButtonState.on_pending.name());

        return buttonQuery.findAll();
    }
}
