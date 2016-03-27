package com.ndipatri.iot.roboButton.events;

// Informational event only
public class ApplicationFocusChangeEvent {

    public boolean inBackground;

    public ApplicationFocusChangeEvent(final boolean inBackground) {
        this.inBackground = inBackground;
    }
}

