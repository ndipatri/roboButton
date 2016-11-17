package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.google.common.base.Predicate;
import com.google.common.collect.Collections2;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.realm.Realm;
import io.realm.RealmQuery;
import io.realm.RealmResults;

/**
 * Local cache of data retrieved via network calls..
 */
public class ButtonDao {

    private static RoboLogger Log = new RoboLogger(ButtonDao.class);
    private Realm realmInstance;

    public ButtonDao() {
        realmInstance = Realm.getDefaultInstance();
    }

    public void replaceButtons(final List<Button> foundButtons) {
        realmInstance.executeTransaction(realm -> {
            realmInstance.delete(Button.class);
            realmInstance.copyToRealm(foundButtons);
        });
    }

    public void replaceButton(final Button updatedButton) {
        realmInstance.executeTransaction(realm -> {
            realmInstance.copyToRealmOrUpdate(updatedButton);
        });
    }

    public Optional<Button> getButton(String buttonId) {
        Button existingButton = realmInstance.where(Button.class).equalTo("id", buttonId).findFirst();

        if (null == existingButton) {
            return Optional.absent();
        }

        return Optional.of(existingButton);
    }

    public RealmResults<Button> getAllConnectedButtons() {
        return getAllConnectedButtonsForBeacon(null);
    }

    /**
     * @param nearbyBeacon If null, all connected buttons are returned.
     */
    public RealmResults<Button> getAllConnectedButtonsForBeacon(EddystoneBeacon nearbyBeacon) {

        RealmQuery<Button> buttonQuery = realmInstance.where(Button.class).notEqualTo("state", ButtonState.offline.name());

        Beacon apiBeacon = null;
        if (null != nearbyBeacon) {
            apiBeacon = new Beacon(nearbyBeacon);
            buttonQuery.equalTo("associatedBeaconId", apiBeacon.getBeaconName());
        }

        return buttonQuery.findAll();
    }
}
