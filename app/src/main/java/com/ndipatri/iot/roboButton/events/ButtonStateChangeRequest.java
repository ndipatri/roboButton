package com.ndipatri.iot.roboButton.events;

import com.ndipatri.iot.roboButton.enums.ButtonState;

public class ButtonStateChangeRequest {

    public ButtonState requestedButtonState;
    public String buttonId;

    public ButtonStateChangeRequest(final String buttonId, final ButtonState requestedButtonState) {
        this.buttonId = buttonId;
        this.requestedButtonState = requestedButtonState;
    }
}
