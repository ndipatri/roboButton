package com.ndipatri.iot.roboButton.models;

import android.util.Log;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.AutoMode;
import com.ndipatri.iot.roboButton.enums.ButtonMode;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.Date;

import io.realm.Realm;
import io.realm.RealmObject;
import io.realm.RealmQuery;
import io.realm.RealmResults;
import io.realm.annotations.PrimaryKey;

public class Button extends RealmObject {

    private static RoboLogger Log = new RoboLogger(Button.class);

    @PrimaryKey
    private String id;

    private String autoMode = AutoMode.none.name();

    // Decides how the button behaves when it is turned 'on'.
    private String switchMode = ButtonMode.spst.name();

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

    public String getAutoMode() {
        return autoMode;
    }

    public void setAutoMode(String autoMode) {
        this.autoMode = autoMode;
    }

    public String getSwitchMode() {
        return switchMode;
    }

    public void setSwitchMode(String switchMode) {
        this.switchMode = switchMode;
    }

    public String getAssociatedBeaconId() {
        return associatedBeaconId;
    }

    public void setAssociatedBeaconId(String associatedBeaconId) {
        this.associatedBeaconId = associatedBeaconId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;

        setLastStateChangeRequested(new Date());
    }

    public Date getLastStateChangeRequested() {
        return lastStateChangeRequested;
    }

    public void setLastStateChangeRequested(Date lastStateChangeRequested) {
        this.lastStateChangeRequested = lastStateChangeRequested;
    }

    public boolean isEnabled() {
        return !state.equals(ButtonState.disabled.name());
    }

    /**
     * @param enabled
     * @return True if the 'enabled' state is different
     * than requested value.
     */
    public boolean setEnabled(boolean enabled) {

        // only if we're changing 'enabled' status do we update
        // actual state.
        if (!isEnabled() && enabled) {

            // we wish to enable the button in
            // the 'off' state
            setState(ButtonState.off_pending.name());
            return true;
        } else
        if (isEnabled() && !enabled) {
            setState(ButtonState.disabled.name());
            return true;
        }

        return false;
    }

    public void toggle() {
        Log.d("toggle()");
        if (getState().equals(ButtonState.on.name())) {
            setState(ButtonState.off_pending.name());
        } else
        if (getState().equals(ButtonState.off.name())) {
            setState(ButtonState.on_pending.name());
        }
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

        boolean isProximalContextEnabled = RBApplication.getInstance().isProximalContextEnabled();

        RealmResults<Button> relevantButtons = null;
        if (isProximalContextEnabled) {

            // Collect current state...
            Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon();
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
                ", autoMode=" + autoMode +
                ", switchMode=" + switchMode +
                ", state=" + state +
                ", lastStateChangeRequested=" + lastStateChangeRequested +
                '}';
    }
}
