package com.ndipatri.iot.roboButton.enums;

import com.ndipatri.iot.roboButton.R;

public enum ButtonState {

    // These are values which could be persisted remotely
    OFFLINE("offline", false, false, false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    ON("on", true, true, true, true, R.drawable.green_button, R.drawable.green_button_small),
    OFF("off", false, true, true, true, R.drawable.red_button, R.drawable.red_button_small),
    DISABLED("disabled", false, false, true, false, R.drawable.blue_button, R.drawable.blue_button_small),

    // These are transient states meant only to be valid locally in memory
    UNKNOWN("unknown", false, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    ON_PENDING("on_pending", true, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    OFF_PENDING("off_pending", false, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    ;

    public String description;

    public boolean value;

    // Is button uiClickable in this state
    public boolean uiClickable;

    public boolean shouldNotify;

    public boolean isCommunicating;

    public int drawableResourceId;

    public int smallDrawableResourceId;


    ButtonState(final String description, final boolean value, final boolean uiClickable, final boolean shouldNotify, final boolean isCommunicating, final int drawableResourceId, final int smallDrawableResourceId) {
        this.description = description;
        this.value = value;
        this.uiClickable = uiClickable;
        this.shouldNotify = shouldNotify;
        this.isCommunicating = isCommunicating;
        this.drawableResourceId = drawableResourceId;
        this.smallDrawableResourceId = smallDrawableResourceId;
    }

    static ButtonState fromString(String stateString) {
        for (ButtonState buttonState : values()) {
            if (buttonState.description.equals(stateString)) {
                return buttonState;
            }
        }

        return UNKNOWN;
    }
}
