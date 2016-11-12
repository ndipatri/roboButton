package com.ndipatri.iot.roboButton.models;

import com.ndipatri.iot.roboButton.enums.ButtonState;

public class Button {

    public Button() {}

    public Button(final Button button) {
        this.id = button.id;
        this.name = button.name;
        this.autoModeEnabled = button.autoModeEnabled;
        this.state = button.state;
        this.associatedBeaconId = button.associatedBeaconId;
    }

    public Button(final String id, final String name, final boolean autoModeEnabled, final ButtonState state, final String associatedBeaconId) {
        this.id = id;
        this.name = name;
        this.autoModeEnabled = autoModeEnabled;
        this.state = state;
        this.associatedBeaconId = associatedBeaconId;
    }

    private String id;
    private String name;
    private boolean autoModeEnabled;
    private String associatedBeaconId;
    private ButtonState state;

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

    public ButtonState getState() {
        return state;
    }

    public String getAssociatedBeaconId() {
        return associatedBeaconId;
    }

    public void setAssociatedBeaconId(String associatedBeaconId) {
        this.associatedBeaconId = associatedBeaconId;
    }

    public void setState(ButtonState state) {
        this.state = state;
    }

    public void enableButton(boolean enable) {
        if (!isEnabled() && enable) {
            setState(ButtonState.off_pending);
        } else if (isEnabled() && !enable) {
            setState(ButtonState.disabled);
        }
    }

    public boolean isEnabled() {
        return state != ButtonState.disabled;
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
