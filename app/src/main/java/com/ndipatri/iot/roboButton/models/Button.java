package com.ndipatri.iot.roboButton.models;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;

import io.realm.Realm;
import io.realm.RealmObject;
import io.realm.RealmQuery;
import io.realm.RealmResults;
import io.realm.annotations.PrimaryKey;

public class Button extends RealmObject {

    public Button() {}

    public Button(final Button button) {
        this.id = button.id;
        this.name = button.name;
        this.autoModeEnabled = button.autoModeEnabled;
        this.state = button.state;
        this.associatedBeaconId = button.associatedBeaconId;
    }

    @PrimaryKey
    private String id;
    private boolean autoModeEnabled;
    private String associatedBeaconId;
    private String name;
    private String state;
    private Date lastStateChangeRequested;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Date getLastStateChangeRequested() {
        return lastStateChangeRequested;
    }

    public void setLastStateChangeRequested(Date lastStateChangeRequested) {
        this.lastStateChangeRequested = lastStateChangeRequested;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isAutoModeEnabled() {
        return autoModeEnabled;
    }

    public void setAutoModeEnabled(boolean autoModeEnabled) {
        this.autoModeEnabled = autoModeEnabled;
    }

    public String getState() {
        return state;
    }

    public String getAssociatedBeaconId() {
        return associatedBeaconId;
    }

    public void setAssociatedBeaconId(String associatedBeaconId) {
        this.associatedBeaconId = associatedBeaconId;
    }

    public void setState(String state) {
        this.state = state;

        setLastStateChangeRequested(new Date());
    }

    public void enableButton(boolean enable) {
        if (!isEnabled() && enable) {
            setState(ButtonState.off_pending.name());
        } else if (isEnabled() && !enable) {
            setState(ButtonState.disabled.name());
        }
    }

    public boolean isEnabled() {
        return !state.equals(ButtonState.disabled.name());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Button button = (Button) o;

        return id != null ? id.equals(button.id) : button.id == null;

    }

    // If Proximal Context is enabled, connected buttons that are associated with a nearby beacon
    // are relevant.
    //
    // If Proximal Context is disabled, all connected buttons are relevant.
    public static RealmResults<Button> getAllRelevantButtons(final Realm realm, final BeaconDao beaconDao) {

        boolean isProximalContextEnabled = RBApplication.getInstance().getProximalContextEnabled();

        RealmResults<Button> relevantButtons = null;
        if (isProximalContextEnabled) {

            // Collect current state...
            Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
            boolean beaconNearby = closestBeaconOptional.isPresent();

            // We only look for buttons that are associated with nearby beacon ...
            if (beaconNearby) {
                relevantButtons = getAllConnectedButtonsForBeacon(realm, closestBeaconOptional.get());
            } else {
                relevantButtons = null;
            }
        } else {
            // we care about all buttons
            relevantButtons = getAllConnectedButtons(realm);
        }

        return relevantButtons;
    }

    public static RealmResults<Button> getAllConnectedButtons(Realm realm) {
        return realm.where(Button.class).notEqualTo("state", ButtonState.offline.name()).findAll();
    }

    public static RealmResults<Button> getAllConnectedButtonsForBeacon(Realm realm, EddystoneBeacon nearbyBeacon) {
        RealmQuery<Button> buttonQuery = realm.where(Button.class).notEqualTo("state", ButtonState.offline.name());

        Beacon apiBeacon = new Beacon(nearbyBeacon);
        buttonQuery.equalTo("associatedBeaconId", apiBeacon.getBeaconName());

        return buttonQuery.findAll();
    }

    public static RealmResults<Button> getAllButtonsInPendingState(Realm realm) {

        RealmQuery<Button> buttonQuery = realm.where(Button.class)
                .equalTo("state", ButtonState.off_pending.name())
                .or()
                .equalTo("state", ButtonState.on_pending.name());

        return buttonQuery.findAll();
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }

    @Override
    public String toString() {
        return "Button{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", autoModeEnabled=" + autoModeEnabled +
                ", state=" + state +
                ", lastStateChangeRequested=" + lastStateChangeRequested +
                '}';
    }
}
