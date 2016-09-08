package com.ndipatri.iot.roboButton.enums;

import com.ndipatri.iot.roboButton.R;

public enum ButtonState {
    OFFLINE(R.string.offline, false, false, false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    CONNECTING(R.string.is_connecting, false, false, false, false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    CONNECTED_BUT_NO_DATA_YET(R.string.is_connecting, false, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    ON(R.string.on, true, true, true, true, R.drawable.green_button, R.drawable.green_button_small),
    OFF(R.string.off, false, true, true, true, R.drawable.red_button, R.drawable.red_button_small),
    ON_PENDING(R.string.is_pending_change, true, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    OFF_PENDING(R.string.is_pending_change, false, false, false, true, R.drawable.yellow_button, R.drawable.yellow_button_small),
    DISABLED(R.string.is_disabled, false, false, true, false, R.drawable.blue_button, R.drawable.blue_button_small)
    ;

    public int descriptionResId;

    public boolean value;

    // Is button uiClickable in this state
    public boolean uiClickable;

    public boolean shouldNotify;

    public boolean isCommunicating;

    public int drawableResourceId;

    public int smallDrawableResourceId;


    ButtonState(final int descriptionResId, final boolean value, final boolean uiClickable, final boolean shouldNotify, final boolean isCommunicating, final int drawableResourceId, final int smallDrawableResourceId) {
        this.descriptionResId = descriptionResId;
        this.value = value;
        this.uiClickable = uiClickable;
        this.shouldNotify = shouldNotify;
        this.isCommunicating = isCommunicating;
        this.drawableResourceId = drawableResourceId;
        this.smallDrawableResourceId = smallDrawableResourceId;
    }
}
