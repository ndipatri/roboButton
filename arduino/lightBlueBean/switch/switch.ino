#include <PinChangeInt.h>

/*************************************************************************/
/* Defines */
/*************************************************************************/
#define KEYCODE_SIZE         4
#define DEBUG 0

/*************************************************************************/
/* Pin Defines */
/*************************************************************************/
int STBY = 3; //standby

// This switch can be either a momentary (spring-loaded push button) or
// SPST (single pole single throw) type.
int SW1 = 5;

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

/*************************************************************************/
void setup() {
  Serial.begin(57600);
  Serial.setTimeout(25);

  pinMode(STBY, OUTPUT);

  attachPinChangeInterrupt(SW1, wakeUp, CHANGE);
  
  // Switch Setup
  pinMode(SW1, INPUT);
  digitalWrite(SW1, HIGH); // Enable internal pullup .. while switch is open (locked), pin will read HIGH
  digitalWrite(STBY, LOW); //enable standby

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
                  sendLockState(lockedState);
    
              } else if (targetCode == unlockCode) {
                  if (lockedState) {
                      if (DEBUG) Serial.println("Unlocking!");
                      lockedState = false;                	          
                  } else {
																						if (DEBUG) Serial.println("Already Unlocked!");
                  }
                  sendLockState(lockedState);
        
              } else if (targetCode == queryCode) {
                  if (DEBUG) {
                      Serial.print("Replying to Query!");
                  }
    
                  sendLockState(lockedState);
              } 
              
              guess_index = 0;
          } // end if code completed
      } // done with current buffer
  } else {
						if (lockedState) {
						    lockedState = false;
						    if (DEBUG) Serial.println("Toggle Unlocked!");
						} else {
							   lockedState = true;
							   if (DEBUG) Serial.println("Toggle Locked!");
						}
  	
      sendLockState(lockedState); 
  }

  if (DEBUG) Serial.println("Done. (guess_index is '" + String(guess_index) + "')");

  if (lockedState) {
      Bean.setLed(255, 0, 0);
  } else {
      Bean.setLed(0, 255, 0);
  }

  saveLockedState(lockedState);
  Bean.sleep(0xFFFFFFFF); // Sleep until a serial message wakes us up
}

// This obviously does nothing, but it does cause the loop() method
// to be called as well.. so it's the perfect 'wake-up' ISR.
void wakeUp() {}

bool retrieveLockedState() {
    return Bean.readScratchNumber(4) > 0;
}

void saveLockedState(bool lockedState) {
    Bean.setScratchNumber(4, lockedState ? 1L : 0L);
}

void sendLockState(bool lockedState) {
  if (lockedState) {
      Serial.print("locked");
   } else {
      Serial.print("unlocked");
   } 
}

