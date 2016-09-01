/*
  Robo.h - Library for controlling Robo devices.
*/

// ensure this library description is only included once
#ifndef Robo_h
#define Robo_h

#if ARDUINO >= 100
#include "Arduino.h"
#else
#include "WProgram.h"
#include "pins_arduino.h"
#include "WConstants.h"
#endif

#include <Adafruit_NeoPixel.h>
#ifdef __AVR__
  #include <avr/power.h>
#endif

#include <PinChangeInt.h>

/*************************************************************************/
/* Defines */
/*************************************************************************/
#define NEOPIXEL_PIN                    2
#define SWITCH_STATE_SCRATCH_NUMBER     4
#define BUTTON_ENABLED_SCRATCH_NUMBER   3

/*************************************************************************/
/* Pin Defines */
/*************************************************************************/

// This switch can be either a momentary (spring-loaded push button) or
// SPST (single pole single throw) type.
int EXTERNAL_SWITCH_PIN = 5;
int SOLID_STATE_RELAY_CONTROL_PIN = 4;

Adafruit_NeoPixel pixels;
bool previousSwitchState = false;
bool previousButtonEnabled = false;
bool firstLoop = true;

// library interface description
class Robo
{
  public:

    Robo(int numberOfPixels, int momentary, int debug, int security);

    void doSetup();
    void doLoop();

  private:

  	void updateLEDState(bool switchState);
  	void showDisabledLEDState();
  	void setLEDOrange();
  	void setLEDGreen();
  	void setLEDRed();
  	void setLEDBlue();

    // How many NeoPixels are attached to the Arduino?
    int _numberOfPixels;

    // If this switch only remains closed momentarily
    int _momentary;

    int _debug;

    // Indicates that this button is only enabled if connected to BT client.
    int _security;
};

Robo::Robo(int numberOfPixels, int momentary, int debug, int security)
{
	_numberOfPixels = numberOfPixels;
  	_momentary = momentary;
  	_debug = debug;
  	_security = security;

	// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
	// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
	// example for more information on possible values.
	pixels = Adafruit_NeoPixel(_numberOfPixels, NEOPIXEL_PIN, NEO_GRB + NEO_KHZ800);
}

void Robo::doSetup() {

  	Serial.begin(57600);
  	Serial.setTimeout(25);

  	pinMode(SOLID_STATE_RELAY_CONTROL_PIN, OUTPUT);

  	// Switch Setup
  	pinMode(EXTERNAL_SWITCH_PIN, INPUT);
  	digitalWrite(EXTERNAL_SWITCH_PIN, HIGH); // Enable internal pullup .. while switch is open (locked), pin will read HIGH

  	pixels.begin(); // This initializes the NeoPixel library.

    // default settings on startup.
    Bean.setScratchNumber(BUTTON_ENABLED_SCRATCH_NUMBER, _security ? 0L : 1L);
    Bean.setScratchNumber(SWITCH_STATE_SCRATCH_NUMBER, 0L);
}

void Robo::doLoop() {

    Bean.sleep(50);

    // While we were asleep, these might have been changed by remotely-connected BT client.
    bool currentSwitchState = Bean.readScratchNumber(SWITCH_STATE_SCRATCH_NUMBER) > 0;

    // If security mode is off, we are always enabled.. Otherwise, we are only enabled when the BT
    // client is connected AND it has enabled this button.
    bool buttonEnabled = !_security ||
                         (Bean.readScratchNumber(BUTTON_ENABLED_SCRATCH_NUMBER)>0 && Bean.getConnectionState());

    if (!buttonEnabled) {

  	    if (_debug) Serial.println("Button Disabled.\n");

        if (firstLoop || previousButtonEnabled) {
  	        Bean.setScratchNumber(SWITCH_STATE_SCRATCH_NUMBER, 0L);
  	        digitalWrite(SOLID_STATE_RELAY_CONTROL_PIN, 0);
            showDisabledLEDState();
        }
    } else {

        // if here, this button is enabled!

        // Check for local toggle
        if (!digitalRead(EXTERNAL_SWITCH_PIN)) {
      	    if (_debug) Serial.println("Local switch toggled!\n");

            delay(50);
            currentSwitchState = !currentSwitchState;
            Bean.setScratchNumber(SWITCH_STATE_SCRATCH_NUMBER, currentSwitchState ? 1L : 0L);
        }

        // Update local relay
  	    digitalWrite(SOLID_STATE_RELAY_CONTROL_PIN, currentSwitchState);

        if (firstLoop || // if first time through
            (currentSwitchState != previousSwitchState) || // or if switch state has changed
            (buttonEnabled && !previousButtonEnabled)) { // or if we're just being re-enabled...

      	    if (_debug) Serial.println("Updating local LEDs!\n");
  	        updateLEDState(currentSwitchState);
  	    }
  	}

  	if (_momentary &&
         currentSwitchState &&
        (currentSwitchState != previousSwitchState)) {

        if (_debug) Serial.println("Momentary Switch Mode: holding for 1 second...\n");

        delay(500);

        if (_debug) Serial.println("Momentary Switch Mode: shutting off!\n");
        Bean.setScratchNumber(SWITCH_STATE_SCRATCH_NUMBER, 0L);
    }

  	previousSwitchState = currentSwitchState;
    previousButtonEnabled = buttonEnabled;

  	firstLoop = false;

    delay(50);
}

void Robo::showDisabledLEDState() {

    Bean.setLed(0, 0, 50);
    setLEDBlue();
}

void Robo::updateLEDState(bool switchState) {

    if (switchState) {
        Bean.setLed(0, 50, 0);
    } else {
        Bean.setLed(50, 0, 0);
    }

	if (switchState) {
        setLEDGreen();
    } else {
        setLEDRed();
    }
}

void Robo::setLEDBlue() {
    setLEDOrange();
  	for(int i=0;i<_numberOfPixels;i++){
    	// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    	delay(30);
    	pixels.setPixelColor(i, pixels.Color(0,0,60)); // Moderately bright green color.

    	pixels.show(); // This sends the updated pixel color to the hardware.
  	}
}

void Robo::setLEDRed() {
    setLEDOrange();
  	for(int i=0;i<_numberOfPixels;i++){
    	// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    	delay(30);
    	pixels.setPixelColor(i, pixels.Color(60,0,0)); // Moderately bright green color.

    	pixels.show(); // This sends the updated pixel color to the hardware.
  	}
}

void Robo::setLEDGreen() {
	setLEDOrange();
	for(int i=0;i<_numberOfPixels;i++){
		// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255

    	delay(30);
    	pixels.setPixelColor(i, pixels.Color(0,60,0)); // Moderately bright green color.

   	 	pixels.show(); // This sends the updated pixel color to the hardware.
  	}
}

void Robo::setLEDOrange() {
	for(int i=0;i<_numberOfPixels;i++){
		// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255

    	delay(10);
    	pixels.setPixelColor(i, pixels.Color(60,60,0)); // Moderately bright green color.

   	 	pixels.show(); // This sends the updated pixel color to the hardware.
  	}
}


#endif













