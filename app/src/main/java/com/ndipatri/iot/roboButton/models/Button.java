package com.ndipatri.iot.roboButton.models;

import android.content.Context;
import android.os.Environment;

import com.ndipatri.iot.roboButton.enums.ButtonMode;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.io.File;
import java.io.IOException;
import java.util.Date;

import io.realm.RealmObject;
import io.realm.annotations.PrimaryKey;

public class Button extends RealmObject {

    private static RoboLogger Log = new RoboLogger(Button.class);

    @PrimaryKey
    private String id;

    private boolean autoMode;

    // Decides how the button behaves when it is turned 'on'.
    private String switchMode = ButtonMode.spst.name();

    private EddystoneBeacon associatedBeacon;
    private String name;
    private String state;
    private Date lastStateChangeRequested;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public boolean isAutoMode() {
        return autoMode;
    }

    public void setAutoMode(boolean autoMode) {
        this.autoMode = autoMode;
    }

    public String getSwitchMode() {
        return switchMode;
    }

    public void setSwitchMode(String switchMode) {
        this.switchMode = switchMode;
    }

    public EddystoneBeacon getAssociatedBeacon() {
        return associatedBeacon;
    }

    public void setAssociatedBeacon(EddystoneBeacon associatedBeacon) {
        this.associatedBeacon = associatedBeacon;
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

    public boolean isOn() {
        return state.equals(ButtonState.on.name());
    }

    public boolean isOff() {
        return state.equals(ButtonState.off.name());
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

    public File getPhotoFile(File filesDir, ButtonState buttonState) {

        if (buttonState == ButtonState.on_pending) {
            buttonState = ButtonState.off;
        } else
        if (buttonState == ButtonState.off_pending) {
            buttonState = ButtonState.on;
        }

        return new File(new File(filesDir, "photos"), "btn_" + buttonState + "_"  + id + ".jpg");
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
                ", associatedBeacon=" + associatedBeacon +
                ", switchMode=" + switchMode +
                ", state=" + state +
                ", lastStateChangeRequested=" + lastStateChangeRequested +
                '}';
    }
}
