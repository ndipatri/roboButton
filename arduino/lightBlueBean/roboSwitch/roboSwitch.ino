#include <Robo.h>

// Number of pixels in Adadfruit Neopixel
int NUMBER_OF_PIXELS = 12;

// Switch will close until opened.
int MOMENTARY = 0;

// Enable-1, Disable=0
int DEBUG = 0;

Robo robo(NUMBER_OF_PIXELS, MOMENTARY, DEBUG);

void setup() {
    robo.doSetup();
}

void loop() {
    robo.doLoop();
}
