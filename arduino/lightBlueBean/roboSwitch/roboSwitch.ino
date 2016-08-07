#include <Robo.h>

// Number of pixels in Adadfruit Neopixel
int NUMBER_OF_PIXELS = 12;

// Switch will close until opened.
int MOMENTARY = 0;

// Enable-1, Disable=0
int DEBUG = 0;

// Indicates that this button is only enabled if connected to BT client.
// If this is false the button will also ignore any 'enable/disable'
// scratch updates from BT client.
int SECURITY = 0;

Robo robo(NUMBER_OF_PIXELS, MOMENTARY, DEBUG, SECURITY);

void setup() {
    robo.doSetup();
}

void loop() {
    robo.doLoop();
}
