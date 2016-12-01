package com.ndipatri.iot.roboButton.models;

import com.ndipatri.iot.roboButton.enums.ButtonState;

import java.util.Date;

import io.realm.RealmObject;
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
