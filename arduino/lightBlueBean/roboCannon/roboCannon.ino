#include <Robo.h>

// Number of pixels in Adadfruit Neopixel
int NUMBER_OF_PIXELS = 24;

// Switch will close until opened.
int MOMENTARY = 1;

// Enable-1, Disable=0
int DEBUG = 0;

Robo robo(NUMBER_OF_PIXELS, MOMENTARY, DEBUG);

void setup() {
    robo.doSetup();
}

void loop() {
    robo.doLoop();
}
