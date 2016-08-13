#include <Adafruit_NeoPixel.h>
#ifdef __AVR__
  #include <avr/power.h>
#endif

#include <PinChangeInt.h>

/*************************************************************************/
/* Defines */
/*************************************************************************/
#define KEYCODE_SIZE         4
#define DEBUG 0
#define NEOPIXEL_PIN         2

// How many NeoPixels are attached to the Arduino?
#define NUMPIXELS      24
//#define NUMPIXELS      12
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

// our position in code guess
int guess_index = 0;
char *targetCode;

// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
// example for more information on possible values.
Adafruit_NeoPixel pixels = Adafruit_NeoPixel(NUMPIXELS, NEOPIXEL_PIN, NEO_GRB + NEO_KHZ800);

/*************************************************************************/
void setup() {
  Serial.begin(57600);
  Serial.setTimeout(25);

  pinMode(STBY, OUTPUT);
  pinMode(SOLID_STATE_RELAY_CONTROL_PIN, OUTPUT);

  attachPinChangeInterrupt(EXTERNAL_SWITCH_PIN, wakeUp, CHANGE);
  
  // Switch Setup
  pinMode(EXTERNAL_SWITCH_PIN, INPUT);
  digitalWrite(EXTERNAL_SWITCH_PIN, HIGH); // Enable internal pullup .. while switch is open (locked), pin will read HIGH
  
  digitalWrite(STBY, LOW); //enable standby

  pixels.begin(); // This initializes the NeoPixel library.
}
/*************************************************************************/
void loop() {

  // wake up serial input (bluetooth module is connect to arduino's STBY pin)
  bool lockedState = retrieveLockedState();

  if (DEBUG) Serial.println("Current lockedState '" + String(lockedState) + "')");   

  size_t length = 10;
  char buffer[length];

  // our position in incoming data
  char incoming_index = 0;

  length = Serial.readBytes(buffer, length);
  if (length > 0) {
      if (DEBUG) Serial.println("Incoming bytes (" + String(length) + "): '" + String(buffer) + "'. (guess_index is '" + String(guess_index) + "')");
    
      for (incoming_index = 0; incoming_index < length; incoming_index++) {
          if (buffer[incoming_index] == 'Q') {
              if (DEBUG) Serial.println("Incoming Query Code!");
    
              targetCode = queryCode;
              guess_index = 0;
              continue;
          } else if (buffer[incoming_index] == 'L') {
              if (DEBUG) Serial.println("Incoming Lock Code!");
    
              targetCode = lockCode;
              guess_index = 0;
              continue;
          } else if (buffer[incoming_index] == 'U') {
              if (DEBUG) Serial.println("Incoming Unlock Code!");
    
              targetCode = unlockCode;
              guess_index = 0;
              continue;
          }
    
          if (DEBUG) Serial.println("Checking '" + String(buffer[incoming_index]) + "' against '" + String(targetCode[guess_index]) + "'.");
          if (buffer[incoming_index] == targetCode[guess_index]) {
              if (DEBUG) Serial.println("Next code byte found!");
              guess_index++;
          }
    
          if (guess_index == KEYCODE_SIZE) {
              if (DEBUG) Serial.println("Code completed!");
              Bean.setLed(0, 0, 255);
    
              if (targetCode == lockCode) {
                  if (lockedState) {
																						if (DEBUG) Serial.println("Already Locked!");
                  } else {
                  	   if (DEBUG) Serial.println("Locking!");
                      lockedState = true;
                  }    
              } else if (targetCode == unlockCode) {
                  if (lockedState) {
                      if (DEBUG) Serial.println("Unlocking!");
                      lockedState = false;                	          
                  } else {
																						if (DEBUG) Serial.println("Already Unlocked!");
                  }        
              } else if (targetCode == queryCode) {
                  if (DEBUG) {
                      Serial.print("Replying to Query!");
                  }
              } 
              
              guess_index = 0;
          } // end if code completed
      } // done with current buffer
  } else {
  	
  	   // if we were awaken with no incoming data, we assume it
  	   // was the toggle switch

      // only enable toggle if connection exists...
      //if (Bean.getConnectionState()) {

      if (true) {
										if (lockedState) {
						    				lockedState = false;
						    				if (DEBUG) Serial.println("Toggle Unlocked!");
										} else {
							   				lockedState = true;
							   				if (DEBUG) Serial.println("Toggle Locked!");
										}
  	   } else {
						    lockedState = false;
							   if (DEBUG) Serial.println("No remote connection. Toggle Locked!");  	   
						}
  }
  
  if (DEBUG) Serial.println("Done. (guess_index is '" + String(guess_index) + "')");

  sendLockStateOverBT(lockedState); 
  updateLocalLockedState(lockedState);
  
  Bean.sleep(0xFFFFFFFF); // Deep Sleep until a serial message wakes us up
}

// This obviously does nothing, but it does cause the loop() method
// to be called as well.. so it's the perfect 'wake-up' ISR.
void wakeUp() {}

bool retrieveLockedState() {
    return Bean.readScratchNumber(4) > 0;
}

void updateLocalLockedState(bool lockedState) {
    // This preserves our current state even through an 
    // arduino deep sleep
    Bean.setScratchNumber(4, lockedState ? 1L : 0L);

    digitalWrite(SOLID_STATE_RELAY_CONTROL_PIN, lockedState);     

    if (lockedState) {
        Bean.setLed(0, 255, 0);
    } else {
        Bean.setLed(255, 0, 0);
    }
    
    if (lockedState) {
        setLEDGreen();
    } else {
        setLEDRed();
    } 
}

void sendLockStateOverBT(bool lockedState) {
  if (lockedState) {
      Serial.print("locked");
   } else {
      Serial.print("unlocked");
   } 
}

void setLEDOrange() {
  for(int i=0;i<NUMPIXELS;i++){
    pixels.setPixelColor(i, pixels.Color(100,61,0)); // Moderately bright green color.
  }
  
  pixels.show(); // This sends the updated pixel color to the hardware.
}

void setLEDRed() {
	 setLEDOrange();
  for(int i=0;i<NUMPIXELS;i++){
    // pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    delay(50);
    pixels.setPixelColor(i, pixels.Color(60,0,0)); // Moderately bright green color.

    pixels.show(); // This sends the updated pixel color to the hardware.
  } 
}


void setLEDGreen() {
		setLEDOrange();
  for(int i=0;i<NUMPIXELS;i++){
    // pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
    
    delay(50);
    pixels.setPixelColor(i, pixels.Color(0,60,0)); // Moderately bright green color.

    pixels.show(); // This sends the updated pixel color to the hardware.
  } 
}
  

