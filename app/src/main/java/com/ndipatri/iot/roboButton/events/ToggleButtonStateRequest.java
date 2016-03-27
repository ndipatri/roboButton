package com.ndipatri.iot.roboButton.events;

/**
 * Created by ndipatri on 1/1/14.
 */
public class ToggleButtonStateRequest {

    public String buttonId;

    public ToggleButtonStateRequest(final String buttonId) {
        this.buttonId = buttonId;
    }
}
