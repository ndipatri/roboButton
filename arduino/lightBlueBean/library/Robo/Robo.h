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

// library interface description
class Robo
{
  public:
    Robo(int numberOfPixels, int momentary, int debug);
    
    void doSetup();
    void doLoop(); 
       
	void sendSwitchStateOverBT(bool switchState);
	void updateLocalSwitchState(bool switchState, bool disabledState);
	bool retrieveSwitchState();
	bool retrieveDisabledState();

	void setLEDGreen();
	void setLEDRed();
	void setLEDBlue();
	
  private:
  
    // How many NeoPixels are attached to the Arduino?
    int _numberOfPixels;
    
    // If this switch only remains closed momentarily
    int _momentary;
    
    int _debug;
};

#endif













