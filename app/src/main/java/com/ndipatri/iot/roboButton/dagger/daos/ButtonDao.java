package com.ndipatri.iot.roboButton.dagger.daos;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;

import io.realm.Realm;
import io.realm.RealmQuery;
import io.realm.RealmResults;

public class ButtonDao {

    public Button getButtonById(final Realm realm, final String id) {
        return realm.where(Button.class).equalTo("id", id).findFirst();
    }

    // If Proximal Context is enabled, connected buttons that are associated with a nearby beacon
    // are relevant.
    //
    // If Proximal Context is disabled, all connected buttons are relevant.
    //
    // Note: given the way these results are constructed, you should not attach a Realm
    // listener to this returned collection.
    public RealmResults<Button> getAllRelevantButtons(final Realm realm) {

        boolean isProximalContextEnabled = RBApplication.getInstance().isProximalContextEnabled();

        RealmResults<Button> relevantButtons;
        if (isProximalContextEnabled) {
            relevantButtons = getAllNearbyButtons(realm);
        } else {
            // we care about all buttons
            relevantButtons = getAllConnectedButtons(realm);
        }

        return relevantButtons;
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
