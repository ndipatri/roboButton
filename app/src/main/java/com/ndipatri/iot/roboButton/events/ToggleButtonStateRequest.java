package com.ndipatri.iot.roboButton.events;

public class ToggleButtonStateRequest {

    public String buttonId;

    public ToggleButtonStateRequest(final String buttonId) {
        this.buttonId = buttonId;
    }
}
