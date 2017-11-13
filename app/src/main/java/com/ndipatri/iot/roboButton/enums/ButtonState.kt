package com.ndipatri.iot.roboButton.enums

import com.ndipatri.iot.roboButton.R

enum class ButtonState(var uiClickable: Boolean,
                       var drawableResourceId: Int,
                       var smallDrawableResourceId: Int) {

    // These are values which could be persisted remotely
    on(true, R.drawable.green_button, R.drawable.green_button_small),
    off(true, R.drawable.red_button, R.drawable.red_button_small),
    disabled(false, R.drawable.blue_button, R.drawable.blue_button_small),

    // If button is not communicating properly with the Particle Cloud
    offline(false, R.drawable.yellow_button, R.drawable.yellow_button_small),

    // These are transient states meant only to be valid locally in memory
    unknown(false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    on_pending(false, R.drawable.yellow_button, R.drawable.yellow_button_small),
    off_pending(false, R.drawable.yellow_button, R.drawable.yellow_button_small)
}
