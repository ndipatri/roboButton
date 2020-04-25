/******************************************************/
//       THIS IS A GENERATED FILE - DO NOT EDIT       //
/******************************************************/

#include "Particle.h"
#line 1 "/Users/ndipat329/development/roboButton/arduino/particle/workbench/roboVent/src/roboVent.ino"
#include <SPI.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
 
void setup();
void loop();
void connectToCloud();
int getDutyCycle();
int updateDutyCycleWithString(String _newDutyCycleString);
int updateDutyCycle(int _newDutyCycle);
int getDutyCycleFromString(String dutyCycleString);
String getDutyCycleStringFromInt(int dutyCycle);
void updateSolenoidState(int _dutyCycle);
void connectToParticleCloud();
void displayText(String text);
void publishParticleLog(String log);
#line 6 "/Users/ndipat329/development/roboButton/arduino/particle/workbench/roboVent/src/roboVent.ino"
Adafruit_SSD1306 display = Adafruit_SSD1306(128, 32, &Wire);

// The solenoid is continuously actuated based on given duty cycle.
//
// The default duty cycle is change from either local INCREMENT or DECREMENT
// switches, OR from a call from the Particle cloud.
//
// Each service loop, we update the duty cycle of the solenoid based on these inputs.
//

int INC_BUTTON = D5; // Tie high to trigger
int DEC_BUTTON = D6; // Tie high to trigger
int SOLENOID = D7; // Will be set to DIGITAL_OUT

// We need to expose our duty cycle as a Particle cloud String variable.
String dutyCycleString;

// If great than 0, this defines a future time when the solenoid should
// change state
int nextSolenoidTransitionTime = -1;
int DUTY_CYCLE_PERIOD_SECONDS = 4;

int DEFAULT_DUTY_CYCLE = 50;

int previousIncButton = LOW;
int previousDecButton = LOW;

// This instructs the core to not connect to the
// Particle cloud until explicitly instructed to
// do so from within our service loop ...
SYSTEM_MODE(MANUAL);

bool first = true;

SerialDebugOutput debugOutput(57600);

void setup() {
    pinMode(SOLENOID, OUTPUT);

    pinMode(INC_BUTTON, INPUT_PULLDOWN);
    pinMode(DEC_BUTTON, INPUT_PULLDOWN);

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", dutyCycleString);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateDutyCycleWithString);

    // A new device is coming online, time for clients to
    // re-up!  This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);
}

void loop() {

    int currentIncButton = digitalRead(INC_BUTTON);
    int currentDecButton = digitalRead(DEC_BUTTON);

    // If the INCREMENT or DECREMENT BUTTON is pressed while powering on,
    // we will disable cloud connectivity...
    bool shouldConnectToParticleCloud = true;
    if (first && ((currentDecButton == HIGH) || (currentIncButton == HIGH))) {
        shouldConnectToParticleCloud = false;
    }

    if (shouldConnectToParticleCloud) {
        connectToParticleCloud();
    }

    boolean incChange = currentIncButton != previousIncButton;
    boolean decChange = currentDecButton != previousDecButton;
    previousIncButton = currentIncButton;
    previousDecButton = currentDecButton;

    // If local input has changed...
    if (first || incChange || decChange) {
        first = false;

        if (incChange) {
            updateDutyCycle(min(getDutyCycle() + 1, 100));
        }
        if (decChange) {
            updateDutyCycle(max(getDutyCycle() - 1, 0));
        }

        publishParticleLog("Local dutyCycle changed to '" + String(getDutyCycle()) + "'.");
    }

    // See if solenoid needs to be switched based on how long it has been on/off
    // since last loop() call
    updateSolenoidState(getDutyCycle());

    delay(200); // save some trees
}

void connectToCloud() {
    displayText("Connecting ...");
    Particle.connect(); // blocking call
}

int getDutyCycle() {
    uint8_t value;
    EEPROM.get(0, value);
    if(value == 0xFF) {
        // EEPROM was empty -> initialize value
        value = DEFAULT_DUTY_CYCLE;
    }

    return value;
}

int updateDutyCycleWithString(String _newDutyCycleString) {
    publishParticleLog("Incoming call to update dutyCycle to '" + _newDutyCycleString + "'.");

    return updateDutyCycle(getDutyCycleFromString(_newDutyCycleString));
}

int updateDutyCycle(int _newDutyCycle) {
    if (_newDutyCycle > 100) _newDutyCycle = 100;
    if (_newDutyCycle < 0) _newDutyCycle = 0;

    EEPROM.write(0, _newDutyCycle);

    // So it's available as Particle Cloud variable.
    dutyCycleString = getDutyCycleStringFromInt(_newDutyCycle);

    return 1;
}

// :: <dutyCycle> ::
int getDutyCycleFromString(String dutyCycleString) {

    int startIndex = dutyCycleString.indexOf(0);
    int endIndex = dutyCycleString.indexOf("::", startIndex);

    return dutyCycleString.substring(startIndex, endIndex).toInt();
}

String getDutyCycleStringFromInt(int dutyCycle) {
    return "::" + String(dutyCycle) + "::";
}

void updateSolenoidState(int _dutyCycle) {

    int solenoidState = digitalRead(SOLENOID);

    int now = Time.now();
    if (nextSolenoidTransitionTime < 0) {
        // First loop for the solenoid. 
        nextSolenoidTransitionTime = now;
    }

    // More than likely, we will be slightly over when we were supposed to
    // switch solenoid.
    int howFarOverOurEdgeInSeconds = now - nextSolenoidTransitionTime;
    if (howFarOverOurEdgeInSeconds > 0) {

        int secondsOfOnTime = ((float)_dutyCycle/100) * DUTY_CYCLE_PERIOD_SECONDS;

        if (solenoidState == LOW) {
            digitalWrite(SOLENOID, HIGH);

            nextSolenoidTransitionTime += 
                secondsOfOnTime - howFarOverOurEdgeInSeconds;
        } else {
            digitalWrite(SOLENOID, LOW);

            nextSolenoidTransitionTime += 
                DUTY_CYCLE_PERIOD_SECONDS - secondsOfOnTime - howFarOverOurEdgeInSeconds;
        }
    }
}

// @return false if program loop should exit
void connectToParticleCloud() {

    if (!WiFi.hasCredentials()) {
        displayText("Setup WiFi");
        delay(200);

        return;
    } else if (WiFi.connecting()) {
        displayText("Connecting ...");
        delay(200);

        return;
    } else if (WiFi.ready()) {
        String wifiSSID = WiFi.SSID();
        displayText("net:" + wifiSSID.substring(0, 20));
    }

    if (!Particle.connected())
    {

        // notice here we block all operation of the button
        // until we get a connection to Particle cloud...
        connectToCloud(); // blocking call
        delay(200);

        publishParticleLog("connected to cloud");
    }

    // resume service loop
    Particle.process();
}

void displayText(String text) {
    // TODO
}

void publishParticleLog(String log) {
    #if PLATFORM_ID == 6 // Photon
      Particle.publish("rbState",
                       "rbLog::" + log,
                       60,
                       PUBLIC);
    #endif

    INFO(log);
}
