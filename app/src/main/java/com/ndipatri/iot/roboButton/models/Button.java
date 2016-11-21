package com.ndipatri.iot.roboButton.models;

import com.ndipatri.iot.roboButton.enums.ButtonState;

import io.realm.RealmObject;
import io.realm.annotations.PrimaryKey;
import io.realm.annotations.Required;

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

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

        if (autoModeEnabled != button.autoModeEnabled) return false;
        if (id != null ? !id.equals(button.id) : button.id != null) return false;
        if (name != null ? !name.equals(button.name) : button.name != null) return false;
        if (associatedBeaconId != null ? !associatedBeaconId.equals(button.associatedBeaconId) : button.associatedBeaconId != null)
            return false;
        return state == button.state;

    }

    @Override
    public int hashCode() {
        int result = id != null ? id.hashCode() : 0;
        result = 31 * result + (name != null ? name.hashCode() : 0);
        result = 31 * result + (autoModeEnabled ? 1 : 0);
        result = 31 * result + (associatedBeaconId != null ? associatedBeaconId.hashCode() : 0);
        result = 31 * result + (state != null ? state.hashCode() : 0);
        return result;
    }

    @Override
    public String toString() {
        return "Button{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", autoModeEnabled=" + autoModeEnabled +
                ", state=" + state +
                '}';
    }
}
