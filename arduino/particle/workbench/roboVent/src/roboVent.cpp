/******************************************************/
//       THIS IS A GENERATED FILE - DO NOT EDIT       //
/******************************************************/

#include "Particle.h"
#line 1 "/Users/ndipat329/development/roboButton/arduino/particle/workbench/roboVent/src/roboVent.ino"
#include <SPI.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <FreeMono12pt7b.h>
 
void setup();
void loop();
int getDutyCycle();
int updateDutyCycleWithString(String _newDutyCycleString);
int updateDutyCycle(int _newDutyCycle);
void displayDutyCycle();
int getDutyCycleFromString(String dutyCycleString);
String getDutyCycleStringFromInt(int dutyCycle);
void updateSolenoidState(int _dutyCycle);
void displayConnectedNetwork();
void connectToParticleCloud();
void clearDisplayIfNecessary();
void displayText(String text);
void publishParticleLog(String log);
#line 7 "/Users/ndipat329/development/roboButton/arduino/particle/workbench/roboVent/src/roboVent.ino"
Adafruit_SSD1306 display = Adafruit_SSD1306(128, 32, &Wire);

// The solenoid is continuously actuated based on given duty cycle.
//
// The duty cycle is changed by local INCREMENT/DECREMENT
// switches or from a Particle Photon cloud call.
//
// Each service loop, we update the duty cycle of the solenoid based on these inputs and
// change solenoid state based on where we are in the duty cycle.
//

int INC_BUTTON = D5; // Tie high to trigger
int DEC_BUTTON = D6; // Tie high to trigger
int SOLENOID = D7; // Will be set to DIGITAL_OUT

int NETWORK_BUTTON = D2; // Tie low to trigger

int STATUS_BUTTON = D3; // Tie low to trigger

// We need to expose our duty cycle as a Particle cloud String variable.
String dutyCycleString;

// If greater than 0, this defines a future time when the solenoid should
// change state
int nextSolenoidTransitionTime = -1;

// Next display clear time
// Certain messages are displayed only momentarily and we can't block
// while doing so.
int nextDisplayClearTime = -1;
int DEFAULT_TEMPORARY_DISPLAY_TIME_SECONDS = 3;

// Total period of duty cycle.  If this value is 4 seconds and 
// duty cycle is .5, the solenoid would be on for 2 seconds and
// off for 2 seconds.
int DUTY_CYCLE_PERIOD_SECONDS = 4;

int DEFAULT_DUTY_CYCLE = 50;

int previousIncButton = LOW;
int previousDecButton = LOW;
int previousNetButton = HIGH;

bool shouldConnectToParticleCloud = true;

// This instructs the core to not connect to the
// Particle cloud until explicitly instructed to
// do so from within our service loop ... This is so the device
// has the ability to operate offline.
SYSTEM_MODE(MANUAL);

bool firstLoop = true;

SerialDebugOutput debugOutput(57600);

void setup() {
    // SSD1306_SWITCHCAPVCC = generate display voltage from 3.3V internally
    display.begin(SSD1306_SWITCHCAPVCC, 0x3C); // Address 0x3C for 128x32

    // Show image buffer on the display hardware.
    // Since the buffer is intialized with an Adafruit splashscreen
    // internally, this will display the splashscreen.
    display.display();
    delay(1000);

    // Clear the buffer.
    display.clearDisplay();
    display.display();

    pinMode(SOLENOID, OUTPUT);

    pinMode(INC_BUTTON, INPUT_PULLDOWN);
    pinMode(DEC_BUTTON, INPUT_PULLDOWN);

    pinMode(NETWORK_BUTTON, INPUT_PULLUP);
    pinMode(STATUS_BUTTON, INPUT_PULLUP);

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", dutyCycleString);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateDutyCycleWithString);

    // A new device is coming online, time for clients to
    // synchronize. This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);
}

void loop() {

    int currentIncButton = digitalRead(INC_BUTTON);
    int currentDecButton = digitalRead(DEC_BUTTON);
    int currentNetButton = digitalRead(NETWORK_BUTTON);

    int currentStatusButton = digitalRead(STATUS_BUTTON);

    boolean incRequest = currentIncButton != previousIncButton;
    boolean decRequest = currentDecButton != previousDecButton;
    boolean netRequest = currentNetButton != previousNetButton;
    previousIncButton = currentIncButton;
    previousDecButton = currentDecButton;
    previousNetButton = currentNetButton;

    if (currentStatusButton == LOW ) {
        displayDutyCycle();
    }

    // If the INCREMENT or DECREMENT BUTTON is pressed while powering on,
    // we will disable cloud connectivity...
    if (netRequest) {
        if (firstLoop) {
            shouldConnectToParticleCloud = false;
        } 

        displayConnectedNetwork();
    }

    if (shouldConnectToParticleCloud) {
        connectToParticleCloud();
    }

    // If local input has changed...
    if (firstLoop || incRequest || decRequest) {
        firstLoop = false;

        if (incRequest) {
            updateDutyCycle(min(getDutyCycle() + 1, 100));
        }
        if (decRequest) {
            updateDutyCycle(max(getDutyCycle() - 1, 0));
        }
    }

    updateSolenoidState(getDutyCycle());

    clearDisplayIfNecessary();
    delay(200); // save some trees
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

    displayDutyCycle();

    publishParticleLog("DutyCycle changed to '" + String(_newDutyCycle) + "'.");

    return 1;
}

void displayDutyCycle() {
    displayText("Duty Cycle is " + String(getDutyCycle()) + "%");
}

// :: <dutyCycle> ::
int getDutyCycleFromString(String dutyCycleString) {
    int endIndex = dutyCycleString.indexOf("::", 2);

    return dutyCycleString.substring(2, endIndex).toInt();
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
    // change solenoid state.
    int howFarOverOurEdgeInSeconds = now - nextSolenoidTransitionTime;
    if (howFarOverOurEdgeInSeconds > 0) {

        int secondsOfOnTime = (((float)_dutyCycle)/100.0) * DUTY_CYCLE_PERIOD_SECONDS;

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

void displayConnectedNetwork() {
    if (shouldConnectToParticleCloud) {
        String wifiSSID = WiFi.SSID();
        displayText("Net SSID:\n" + wifiSSID.substring(0, 20));
    } else {
        displayText("WiFi\ndisabled.");
    }
}

// @return false if program loop should exit
void connectToParticleCloud() {

    if (!WiFi.hasCredentials()) {
        displayText("Please Setup WiFi");
        delay(200);

        return;
    } else if (WiFi.connecting()) {
        displayText("Connecting\n...");
        delay(200);

        return;
    }

    if (!Particle.connected()) {
        // notice here we block all operation of the button
        // until we get a connection to Particle cloud...
        displayText("Connecting\n...");
        Particle.connect(); 
        delay(200);

        publishParticleLog("connected to cloud");
    }

    // resume service loop
    Particle.process();
}

void clearDisplayIfNecessary() {
    if (nextDisplayClearTime > 0 && nextDisplayClearTime < Time.now()) {
        display.clearDisplay();
        display.display();
        nextDisplayClearTime = -1;
    }
}

void displayText(String text) {
    display.clearDisplay();
    display.setTextSize(2);
    display.setTextWrap(true);
    display.setTextColor(WHITE);
    display.setCursor(0,0);
    display.println(text);
    display.setCursor(0,0);
    display.display();

    nextDisplayClearTime = Time.now() + DEFAULT_TEMPORARY_DISPLAY_TIME_SECONDS;
}

void publishParticleLog(String log) {
    Particle.publish("rbState",
                     "rbLog::" + log,
                     60,
                     PUBLIC);

    INFO(log);
}