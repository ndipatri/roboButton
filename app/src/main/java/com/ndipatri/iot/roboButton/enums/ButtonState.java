package com.ndipatri.iot.roboButton.enums;

import com.ndipatri.iot.roboButton.R;

public enum ButtonState {

    // These are values which could be persisted remotely
    on (true, true, R.drawable.green_button, R.drawable.green_button_small),
    off (false, true, R.drawable.red_button, R.drawable.red_button_small),
    disabled (false, false, R.drawable.blue_button, R.drawable.blue_button_small),

    // If button is not communicating properly with the Particle Cloud
    offline (false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),

    // These are transient states meant only to be valid locally in memory
    unknown (false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    on_pending (true, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    off_pending (false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    ;

    public boolean value;

    public boolean uiClickable;

    public int drawableResourceId;

    public int smallDrawableResourceId;


    ButtonState(final boolean value, final boolean uiClickable, final int drawableResourceId, final int smallDrawableResourceId) {
        this.value = value;
        this.uiClickable = uiClickable;
        this.drawableResourceId = drawableResourceId;
        this.smallDrawableResourceId = smallDrawableResourceId;
    }
}
