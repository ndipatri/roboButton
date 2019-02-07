package com.ndipatri.iot.roboButton.enums

enum class ButtonMode {
    spst, // single-pole, single-throw.. a normal on/off switch
    momentary, // spring-loaded contact so it stays 'on' only momentarily.
    momentary_alt //  momentarily and alternately triggers two different outputs
                  //  on hardware platform (e.g. load, fire, load, fire, etc.)
}
