#include <SPI.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <FreeMono12pt7b.h>
#include "Adafruit_MPRLS.h"
#include <neopixel.h>

 
Adafruit_SSD1306 display = Adafruit_SSD1306(128, 32, &Wire);

int INC_BUTTON = D3; // Tie high to trigger
int DEC_BUTTON = D4; // Tie high to trigger
int LAUNCH_BUTTON = D5; // Tie high to trigger

int LAUNCH_RELAY = D6; // Will be set to DIGITAL_OUT
int PUMP_RELAY = D8; // Will be set to DIGITAL_OUT
int PIXEL_PIN = D7;

int NETWORK_BUTTON = D2; // Tie low to trigger

// We need to expose our PSI as a Particle cloud String variable.
String rangeStringForCloud;

// Next display clear time. All messages are displayed only 
// momentarily and we can't block while doing so.
int nextDisplayClearTime = -1;
int DEFAULT_TEMPORARY_DISPLAY_TIME_MILLIS = 4000;

// The position of the 'active' button.  It is assumed INC and DEC
// buttons are mutually exclusive (e.g. 2 pole rocker switch)
int previousButtonPosition = LOW;

// NET button is acive LOW
bool shouldConnectToParticleCloud = true;
bool networkConnected = false;

int previousLaunchButton = LOW;

int lastMeasuredPSIValue;

// We don't want to poll the pressure sensor every cycle
long nextPressureCheckTimeMillis = -1;
long PRESSURE_SENSOR_POLL_INTERVAL_MILLIS = 8000;
int MAX_PRESSURE_ESCAPE_VALUE = 100;

// How many PRESSURE_SENSOR_POLL_INTERVAL_MILLIS intervals we pump air
// AFTER our pressure sensor has maxed out. 
int postPumpCount = -1;

int MAX_POST_PUMP_COUNT = 3;
int MIN_POST_PUMP_COUNT = 1;

// The number of 'post pumps' defines our range.
char *rangeLabels[] = {"Short", 
                       "Medium",
                       "Long"};

// You dont *need* a reset and EOC pin for most uses, so we set to -1 and don't connect
#define RESET_PIN  -1  // set to any GPIO pin # to hard-reset on begin()
#define EOC_PIN    -1  // set to any GPIO pin to read end-of-conversion by pin
Adafruit_MPRLS mpr = Adafruit_MPRLS(RESET_PIN, EOC_PIN);

// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
// example for more information on possible values.
Adafruit_NeoPixel colorStrip = Adafruit_NeoPixel(8, PIXEL_PIN, WS2812B);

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

    pinMode(LAUNCH_RELAY, OUTPUT);
    pinMode(PUMP_RELAY, OUTPUT);

    pinMode(INC_BUTTON, INPUT_PULLDOWN);
    pinMode(DEC_BUTTON, INPUT_PULLDOWN);
    pinMode(LAUNCH_BUTTON, INPUT_PULLDOWN);

    pinMode(NETWORK_BUTTON, INPUT_PULLUP);

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", rangeStringForCloud);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateRangeFromCloud);

    // A new device is coming online, time for clients to
    // synchronize. This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);

    if (! mpr.begin()) {
        displayText("Pressure sensor failure. Check wiring.");
        while (1) {
            delay(10);
        }
    }

    colorStrip.begin();
}

void loop() {
    checkNetworkButton();
    checkLaunchButton();

    checkForLocalValueChange();

    checkAndUpdatePressureIfNecessary();

    updateDisplayIfNecessary();

    firstLoop = false;
    delay(50); // save some trees
}

void checkNetworkButton() {
    if (digitalRead(NETWORK_BUTTON) == LOW) { // ACTIVE LOW
        if (firstLoop) {
            shouldConnectToParticleCloud = false;
        } 

        displayConnectedNetwork();
    }

    if (shouldConnectToParticleCloud) {
        connectToParticleCloud();
    }
}

void checkLaunchButton() {
    int currentLaunchButton = digitalRead(LAUNCH_BUTTON); // active high

    if (currentLaunchButton == HIGH) {
        if (previousLaunchButton == LOW) {
            // Rising edge detected
            actuateLaunchRelay();
        }
    }

    previousLaunchButton = currentLaunchButton;
}

void checkForLocalValueChange() {
    // Detect local change requests...
    int currentIncButton = digitalRead(INC_BUTTON);
    int currentDecButton = digitalRead(DEC_BUTTON);

    // It is assumed INC and DEC buttons are mutually exclusive 
    // (e.g. 2 pole rocker switch.. For this reason, we can
    // treat them as a single input
    int currentButtonPosition = LOW;
    int changeDirection = 0;
    if (currentIncButton == HIGH) {
        changeDirection = +1;
        currentButtonPosition = HIGH;
    } else 
    if (currentDecButton == HIGH) {
        changeDirection = -1;
        currentButtonPosition = HIGH;
    }

    int changeReqValue = 0;
    if (currentButtonPosition == HIGH) {
        if (previousButtonPosition == LOW) {
            // Rising edge detected
            changeReqValue = changeDirection;    
        }
    }
    previousButtonPosition = currentButtonPosition;

    int currentRangeValue = getCurrentRangeValue();
    if (changeReqValue > 0) {
        // increase requested
        if (currentRangeValue == MAX_POST_PUMP_COUNT) {
            updateRangeValue(MIN_POST_PUMP_COUNT);
        } else {
            updateRangeValue(currentRangeValue + 1);
        }
    } else
    if (changeReqValue < 0) {
        // decrease requested
        if (currentRangeValue == MIN_POST_PUMP_COUNT) {
            updateRangeValue(MAX_POST_PUMP_COUNT);
        } else {
            updateRangeValue(currentRangeValue - 1);
        }
    }
}

int getCurrentRangeValue() {
    uint8_t value;
    EEPROM.get(0, value);
    if(value == 0xFF) {
        // EEPROM was empty -> initialize value
        value = MIN_POST_PUMP_COUNT;
    }

    return (int)value;
}

int updateRangeFromCloud(String _newRangeString) {
    publishParticleLog("Incoming call to update Range to '" + _newRangeString + "'.");

    // HACK ALERT
    // Incoming will look like: ::on::2::
   _newRangeString = _newRangeString.substring(_newRangeString.indexOf("on")+2);

    return updateRangeValue(getRangeFromString(_newRangeString));
}

int updateRangeValue(int _newRangeValue) {
    if (_newRangeValue > MAX_POST_PUMP_COUNT) _newRangeValue = MAX_POST_PUMP_COUNT;
    if (_newRangeValue < MIN_POST_PUMP_COUNT) _newRangeValue = MIN_POST_PUMP_COUNT;

    EEPROM.write(0, _newRangeValue);

    // So it's available as Particle Cloud variable.
    rangeStringForCloud = renderRangeStringForCloud(_newRangeValue);

    displayText("Range set to " + String(rangeLabels[getCurrentRangeValue()-1]));

    publishParticleLog("Range set to '" + String(_newRangeValue) + "'.");

    publishStateUpdateEvent(_newRangeValue);

    return 1;
}

// :: <Range> ::
int getRangeFromString(String rangeString) {
    int endIndex = rangeString.indexOf("::", 2);

    return rangeString.substring(2, endIndex).toInt();
}

String renderRangeStringForCloud(int range) {
    return "::on::" + String(range) + "::";
}

void checkAndUpdatePressureIfNecessary() {

    int currentPumpRelayState = digitalRead(PUMP_RELAY);

    long now = millis();

    if (nextPressureCheckTimeMillis <= now) {

        if (currentPumpRelayState == HIGH) {
            updateColorStrip(50, 50, 0); // yellow
            displayText("Pumping...");
        }   

        // time to check pressure!
        float currentPSI = measurePSI();

        if (currentPSI < MAX_PRESSURE_ESCAPE_VALUE) {
            // PSI is below target. Make sure we're pumping air! 
            if (currentPumpRelayState == LOW) {
                digitalWrite(PUMP_RELAY, HIGH);
            }
        } else {
            // Target PSI acquired.
            //
            // We will wait a specific number of PRESSURE_SENSOR_POLL_INTERVAL_MILLIS
            // intervals and THEN turn off pump.  This is because our pressure sensor
            // maxes out way below the desired PSI for launching ping pong balls!
            if (currentPumpRelayState == HIGH) {
                if (postPumpCount >= getCurrentRangeValue()) {
                    updateColorStrip(0, 50, 0); // green
                    digitalWrite(PUMP_RELAY, LOW);
                    postPumpCount = -1;
                } else {
                    postPumpCount += 1;
                }
            }
        }

        nextPressureCheckTimeMillis = millis() + PRESSURE_SENSOR_POLL_INTERVAL_MILLIS;
    } 
}

void actuateLaunchRelay() {
    displayText("Fire!");
    updateColorStrip(50, 0, 0); // red

    digitalWrite(LAUNCH_RELAY, HIGH);

    delay(500);

    digitalWrite(LAUNCH_RELAY, LOW);

    delay(500);
    updateColorStrip(0, 50, 0); // red
}

float measurePSI() {
    int measuredPSIValue = mpr.readPressure()/68.947572932;
    
    // If the sensor goes above 30psi, it returns 0.
    if (measuredPSIValue == 0) {
        measuredPSIValue = MAX_PRESSURE_ESCAPE_VALUE; // escape value indicating over 30psi
    }

    // The device returns 14psi if at atmosphere, we want it to read
    // 0psi at atmosphere.
    lastMeasuredPSIValue = measuredPSIValue - 14;

    delay(200);

    return measuredPSIValue;
}

void displayIdleText() {

    String displayString = "PSI is " + String(lastMeasuredPSIValue);

    if (lastMeasuredPSIValue > 30) {
        displayString = "PSI is >30";
    }

    displayString += "  (" + String(rangeLabels[getCurrentRangeValue()-1]) + ")";

    displayText(displayString);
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

        updateColorStrip(50, 50, 0); // yellow
        delay(200);

        return;
    }

    if (!Particle.connected()) {
        // notice here we block all operation of the button
        // until we get a connection to Particle cloud...
        Particle.connect(); 
        delay(200);

        publishParticleLog("connected to cloud");
    } else {
        if (!networkConnected) {
            displayText("Connected.");
            updateColorStrip(0, 50, 0); // green
            networkConnected = true;
        }
    }

    // resume service loop
    Particle.process();
}

bool isDisplayBusy() {
    return nextDisplayClearTime > 0;
}

void updateDisplayIfNecessary() {
    if (nextDisplayClearTime > 0 && nextDisplayClearTime < millis()) {
        display.clearDisplay();
        display.display();
        nextDisplayClearTime = -1;

        if (!isDisplayBusy()) {
            displayIdleText();
        }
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

    nextDisplayClearTime = millis() + DEFAULT_TEMPORARY_DISPLAY_TIME_MILLIS;
}

void publishParticleLog(String log) {
    Particle.publish("rbState",
                     "rbLog::" + log,
                     60,
                     PUBLIC);

    INFO(log);
}

void publishStateUpdateEvent(int psi) {
    // clients need to update their state representation
    // for this particle!
    Particle.publish("rbState",
                     "rbState" + renderRangeStringForCloud(psi),
                     60,
                     PUBLIC);
}

void updateColorStrip(int red, int green, int blue) {
    for(int i=0 ; i<8 ; i++){
        // pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
        delay(30);
        colorStrip.setPixelColor(i, colorStrip.Color(red,green,blue)); // Moderately bright green color.

        colorStrip.show(); // This sends the updated pixel color to the hardware.
    }
}