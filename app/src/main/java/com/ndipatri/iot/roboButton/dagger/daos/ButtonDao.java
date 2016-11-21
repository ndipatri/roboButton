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
import io.realm.RealmChangeListener;
import io.realm.RealmQuery;
import io.realm.RealmResults;

/**
 * Local cache of data retrieved via network calls..
 */
public class ButtonDao {

    private static RoboLogger LOG = new RoboLogger(ButtonDao.class);

    // Realm has a requirement that you can only use the Realm instance
    // created in the curren thread.
    private static final ThreadLocal<Realm> realmThreadLocal =
            new ThreadLocal<Realm>() {
                @Override
                protected Realm initialValue() {
                    return Realm.getDefaultInstance();
                }
            };

    private Realm getRealmInstance() {
        return realmThreadLocal.get();
    }


    public void createOrUpdate(final List<Button> foundButtons) {
        getRealmInstance().executeTransaction(realm -> {
            for (Button button : foundButtons) {
                getRealmInstance().copyToRealmOrUpdate(new Button(button));
            }
        });
    }

    /**
     * This does NOT join the passed object to the Realm.. It creates a copy and joins
     * THAT to the Realm.. This is so the passed object can continue to be modified as
     * a 'detached' object elsewhere.  @see getLiveButton
     * @param updatedButton
     */
    public void createOrUpdate(final Button updatedButton) {

        // We don't want the passed object to be made 'alive', so we copy before
        // joining to persistence context...
        getRealmInstance().executeTransaction(realm -> ButtonDao.this.getRealmInstance().copyToRealmOrUpdate(new Button(updatedButton)));
    }

    /**
     * A dead button will NOT automatically update and cannot be subscribed to
     * for live updates.  It can be changed and thus can be submitted back
     * to this dao later for updating (@see update).
     * @param buttonId
     * @return
     */
    public Optional<Button> getDeadButton(String buttonId) {
        Button existingButton = getRealmInstance().where(Button.class).equalTo("id", buttonId).findFirst();

        if (null == existingButton) {
            return Optional.absent();
        }

        return Optional.of(getRealmInstance().copyFromRealm(existingButton));
    }

    /**
     * A 'live' Realm button will automatically createOrUpdate and can therefore be subscribed to
     * for live updates.  It CANNOT be changed in an way!
     * @param buttonId
     * @return
     */
    public Optional<Button> getLiveButton(String buttonId) {
        Button existingButton = getRealmInstance().where(Button.class).equalTo("id", buttonId).findFirst();

        if (null == existingButton) {
            return Optional.absent();
        }

        return Optional.of(existingButton);
    }

    /**
     * This returns live object.  So they should NOT be modified.
     * @return
     */
    public RealmResults<Button> getAllConnectedButtons() {
        return getAllConnectedButtonsForBeacon(null);
    }

    /**
     * This returns live object.  So they should NOT be modified.
     *
     * @param nearbyBeacon If null, all connected buttons are returned.
     */
    public RealmResults<Button> getAllConnectedButtonsForBeacon(EddystoneBeacon nearbyBeacon) {

        RealmQuery<Button> buttonQuery = getRealmInstance().where(Button.class).notEqualTo("state", ButtonState.offline.name());

        Beacon apiBeacon = null;
        if (null != nearbyBeacon) {
            apiBeacon = new Beacon(nearbyBeacon);
            buttonQuery.equalTo("associatedBeaconId", apiBeacon.getBeaconName());
        }

        return buttonQuery.findAll();
    }

    public void subscribeToAllButtonEvents(RealmChangeListener changeListener) {
        getRealmInstance().addChangeListener(changeListener);
    }
}
