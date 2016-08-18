#include <Robo.h>

// Number of pixels in Adadfruit Neopixel
int NUMBER_OF_PIXELS = 24;

// Switch will close only for 2 seconds.
int MOMENTARY = 1;

// Enable-1, Disable=0
int DEBUG = 1;

int ENABLE_ON_CONNECT_ONLY = 1;

Robo robo(NUMBER_OF_PIXELS, MOMENTARY, ENABLE_ON_CONNECT_ONLY, DEBUG);

void setup() {
    robo.doSetup();
}

void loop() {
    robo.doLoop();
}
