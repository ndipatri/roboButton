/*
  Robo.cpp - Library for controlling Robo devices.
  Created by Nicholas DiPatri, August 2016
  Released into the public domain.
*/

#include "Robo.h"

#include <Adafruit_NeoPixel.h>
#ifdef __AVR__
  #include <avr/power.h>
#endif

#include <PinChangeInt.h>

/*************************************************************************/
/* Defines */
/*************************************************************************/
#define KEYCODE_SIZE         4
#define NEOPIXEL_PIN         2


/*************************************************************************/
/* Pin Defines */
/*************************************************************************/
int STBY = 3; //standby

// This switch can be either a momentary (spring-loaded push button) or
// SPST (single pole single throw) type.
int EXTERNAL_SWITCH_PIN = 5;

int SOLID_STATE_RELAY_CONTROL_PIN = 4;


/*************************************************************************/
/* Global Variables */
/*************************************************************************/
/* Define the unlock keycode from the sandbox */
char lockCode[] = {'1', '2', '3', '4'};
char unlockCode[] = {'1', '2', '3', '4'};
char queryCode[] = {'1', '2', '3', '4'};
char enableCode[] = {'1', '2', '3', '4'};
char disableCode[] = {'1', '2', '3', '4'};

// our position in code guess
int guess_index = 0;
char *targetCode;
Adafruit_NeoPixel pixels;

// This obviously does nothing, but it does cause the loop() method
// to be called as well.. so it's the perfect 'wake-up' ISR.
void onWake() {}

Robo::Robo(int numberOfPixels, int momentary, int debug)
{
	_numberOfPixels = numberOfPixels;
  	_momentary = momentary;
  	_debug = debug;
  
	// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
	// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
	// example for more information on possible values.
	pixels = Adafruit_NeoPixel(_numberOfPixels, NEOPIXEL_PIN, NEO_GRB + NEO_KHZ800);	
}

void Robo::doSetup() {
	
  	Serial.begin(57600);
  	Serial.setTimeout(25);

  	pinMode(STBY, OUTPUT);
  	pinMode(SOLID_STATE_RELAY_CONTROL_PIN, OUTPUT);

  	attachPinChangeInterrupt(EXTERNAL_SWITCH_PIN, onWake, CHANGE);
  
  	// Switch Setup
  	pinMode(EXTERNAL_SWITCH_PIN, INPUT);
  	digitalWrite(EXTERNAL_SWITCH_PIN, HIGH); // Enable internal pullup .. while switch is open (locked), pin will read HIGH
  
  	digitalWrite(STBY, LOW); //enable standby

  	pixels.begin(); // This initializes the NeoPixel library.
}

bool Robo::retrieveSwitchState() {
    return Bean.readScratchNumber(1) > 0;
}

bool Robo::retrieveDisabledState() {
    return Bean.readScratchNumber(2) > 0;
}

void Robo::setLEDRed() {
  	for(int i=0;i<_numberOfPixels;i++){
    	// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    	delay(10);
    	pixels.setPixelColor(i, pixels.Color(60,0,0)); // Moderately bright green color.

    	pixels.show(); // This sends the updated pixel color to the hardware.
  	} 
}

void Robo::setLEDGreen() {
	for(int i=0;i<_numberOfPixels;i++){
		// pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    
    	delay(10);
    	pixels.setPixelColor(i, pixels.Color(0,60,0)); // Moderately bright green color.

   	 	pixels.show(); // This sends the updated pixel color to the hardware.
  	} 
}


void Robo::setLEDBlue() {
  	for(int i=0;i<_numberOfPixels;i++){
    	pixels.setPixelColor(i, pixels.Color(0,0,61)); // Moderately bright green color.
  	}
  
	pixels.show(); // This sends the updated pixel color to the hardware.
}

void Robo::updateLocalSwitchState(bool switchState, bool disabledState) {
    // This preserves our current state even through an 
    // arduino deep sleep
    Bean.setScratchNumber(1, switchState ? 1L : 0L);
    Bean.setScratchNumber(2, disabledState ? 1L : 0L);

    digitalWrite(SOLID_STATE_RELAY_CONTROL_PIN, switchState);     

    if (!Bean.getConnectionState() || disabledState) {
    	setLEDBlue();
        Bean.setLed(0, 0, 255);
    } else {
		if (switchState) {
			Bean.setLed(0, 255, 0);
		} else {
			Bean.setLed(255, 0, 0);
		}
	
		if (switchState) {
			setLEDGreen();
		} else {
			setLEDRed();
		}
    }
}

void Robo::sendSwitchStateOverBT(bool switchState) {
	if (switchState) {
      	Serial.print("locked");
   	} else {
      	Serial.print("unlocked");
   	} 
}

void Robo::doLoop() {

    if (_debug) Serial.println("Awake!");

    // wait a bit before reading scratch values...
    Bean.sleep(250);

	// wake up serial input (bluetooth module is connect to arduino's STBY pin)
  	bool switchState = retrieveSwitchState();
	bool disabledState = retrieveDisabledState();

  	if (_debug) Serial.println("Current switchState '(" + String(switchState) + "')");   

  	size_t length = 10;
  	char buffer[length];

  	// our position in incoming data
  	char incoming_index = 0;

  	length = Serial.readBytes(buffer, length);
  	if (length > 0) {
    	if (_debug) Serial.println("Incoming bytes (" + String(length) + "): '" + String(buffer) + "'. (guess_index is '" + String(guess_index) + "')");
    
      	for (incoming_index = 0; incoming_index < length; incoming_index++) {
        	if (buffer[incoming_index] == 'Q') {
              	if (_debug) Serial.println("Incoming Query Code!");
    
              	targetCode = queryCode;
              	guess_index = 0;
              	continue;
          	} else if (buffer[incoming_index] == 'L') {
              	if (_debug) Serial.println("Incoming Lock Code!");
    
              	targetCode = lockCode;
              	guess_index = 0;
              	continue;
          	} else if (buffer[incoming_index] == 'U') {
              	if (_debug) Serial.println("Incoming Unlock Code!");
    
              	targetCode = unlockCode;
              	guess_index = 0;
              	continue;
          	} else if (buffer[incoming_index] == 'D') {
              	if (_debug) Serial.println("Incoming Disable Code!");
    
              	targetCode = disableCode;
              	guess_index = 0;
              	continue;
          	} else if (buffer[incoming_index] == 'E') {
              	if (_debug) Serial.println("Incoming Unlock Code!");
    
              	targetCode = enableCode;
              	guess_index = 0;
              	continue;
          	} 
          	          	 
          	if (_debug) Serial.println("Checking '" + String(buffer[incoming_index]) + "' against '" + String(targetCode[guess_index]) + "'.");
          	if (buffer[incoming_index] == targetCode[guess_index]) {
              	if (_debug) Serial.println("Next code byte found!");
              	guess_index++;
          	}
    
          	if (guess_index == KEYCODE_SIZE) {
              	if (_debug) Serial.println("Code completed!");
              	Bean.setLed(0, 0, 255);
    
              	if (targetCode == lockCode) {
                  	if (switchState) {
						if (_debug) Serial.println("Already Locked!");
                	} else {
                		if (_debug) Serial.println("Locking!");
                    	switchState = true;
                	}    
            	} else if (targetCode == unlockCode) {
        			if (switchState) {
                		if (_debug) Serial.println("Unlocking!");
                    	switchState = false;                	          
                	} else {
						if (_debug) Serial.println("Already Unlocked!");
                	}        
            	} else if (targetCode == queryCode) {
            		if (_debug) Serial.print("Replying to Query!");
            	} else if (targetCode == enableCode) {
            		if (_debug) Serial.print("Enabling local change!");
                    disabledState = false;
            	} else if (targetCode == disableCode) {
            		if (_debug) Serial.print("Disabling local change!");
                	disabledState = true;
            	}               
            	guess_index = 0;
          	} // end if code completed
      	} // done with current buffer
  	} else {
  	
  	   	// if we were awaken with no incoming data, we assume it
  	   	// was the toggle switch

		if (disabledState) {
		   switchState = false;
		} else
		
		// only enable toggle if connection exists...
      	if (Bean.getConnectionState()) {
			if (switchState) {
				switchState = false;
				if (_debug) Serial.println("Toggle Unlocked!");
			} else {
				switchState = true;
				if (_debug) Serial.println("Toggle Locked!");
			}
  	   	} else {
  	   	   // If we're not connected, keep switch open
  	   	   if (_debug) Serial.println("No remote connection!");   	   
		   switchState = false;
		}
  	}
  
  	if (_debug) Serial.println("Done. (guess_index is '" + String(guess_index) + "')");

  	sendSwitchStateOverBT(switchState); 
  	updateLocalSwitchState(switchState, disabledState);

  	// We only want to 'fire' the cannon for a couple seconds.. then revert
  	// to not firing.
  	if (switchState && _momentary) {
      	switchState = false;
      
      	sendSwitchStateOverBT(switchState); 
      	updateLocalSwitchState(switchState, disabledState);  
  	}

  	Bean.sleep(0xFFFFFFFF); // Deep Sleep until a serial message wakes us up
} // end doLoop








