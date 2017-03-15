package com.ndipatri.iot.roboButton.dagger.daos;

import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;

import io.realm.Realm;
import io.realm.RealmQuery;
import io.realm.RealmResults;

public class ButtonDao {

    public Button getButtonById(final Realm realm, final String id) {
        return realm.where(Button.class).equalTo("id", id).findFirst();
    }

    public RealmResults<Button> getAllConnectedButtons(Realm realm) {
        return realm.where(Button.class)
                .notEqualTo("state", ButtonState.offline.name())
                .findAll();
    }

    public RealmResults<Button> getAllNearbyButtons(Realm realm) {
        return realm.where(Button.class)
                .notEqualTo("state", ButtonState.offline.name())
                .equalTo("associatedBeacon.inRange", true)
                .findAll();
    }

    public RealmResults<Button> getAllButtonsInPendingState(Realm realm) {

        RealmQuery<Button> buttonQuery = realm.where(Button.class)
                .equalTo("state", ButtonState.off_pending.name())
                .or()
                .equalTo("state", ButtonState.on_pending.name());

        return buttonQuery.findAll();
    }
}
