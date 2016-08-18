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
    Robo(int numberOfPixels, int momentary, int enableOnConnect, int debug);
    
    void doSetup();
    void doLoop(); 
       
	void sendSwitchStateOverBT(bool switchState);
	void updateLocalSwitchState(bool switchState, int numberOfPixels);

	void setLEDGreen(int numberOfPixels);
	void setLEDRed(int numberOfPixels);
	void setLEDOrange(int numberOfPixels);
	
	// How many NeoPixels are attached to the Arduino?
	void setNumberOfPixelsValue(int numberOfPixels);
	int retrieveNumberOfPixelsValue();
	
	void setSwitchState(int switchState);
	bool retrieveSwitchState();
	
    void setDebugValue(int debug);
    bool retrieveDebugValue();
    
    // If this switch only remains closed momentarily
    void setMomentaryValue(int momentary);
    bool retrieveMomentaryValue();  
      
	// If true, will disable local toggle if remote BT device
    // is not connected.
    void setEnableOnConnectOnlyValue(int momentary);
    bool retrieveEnableOnConnectOnlyValue();     
	
  private:
};

#endif













