package com.ndipatri.iot.roboButton.events;

public class ButtonEnabledStateRequest {

    public boolean enabled;
    public String buttonId;

    public ButtonEnabledStateRequest(final String buttonId, final boolean enabled) {
        this.buttonId = buttonId;
        this.enabled = enabled;
    }
}
