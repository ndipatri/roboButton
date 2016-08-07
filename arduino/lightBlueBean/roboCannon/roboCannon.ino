#include <Robo.h>

// Number of pixels in Adadfruit Neopixel
int NUMBER_OF_PIXELS = 24;

// Switch will close until opened.
int MOMENTARY = 1;

// Enable-1, Disable=0
int DEBUG = 0;

// Indicates that this button is only enabled if connected to BT client.
// If this is false the button will also ignore any 'enable/disable'
// scratch updates from BT client.
int SECURITY = 1;

Robo robo(NUMBER_OF_PIXELS, MOMENTARY, DEBUG, SECURITY);

void setup() {
    robo.doSetup();
}

void loop() {
    robo.doLoop();
}
