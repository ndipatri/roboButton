#include <neopixel.h>
#include <Adafruit_SSD1306.h>

Adafruit_SSD1306 display(D0, D1, D2, D4, D3);

#define NUMFLAKES 10
#define XPOS 0
#define YPOS 1
#define DELTAY 2

#define LOGO16_GLCD_HEIGHT 16
#define LOGO16_GLCD_WIDTH  16

#if (SSD1306_LCDHEIGHT != 64)
    #error("Height incorrect, please fix Adafruit_SSD1306.h!");
#endif

  int LAUNCH_BUTTON = D5; // momentary.. active LOW
  int LAUNCH_RELAY = D7;
  int PIXEL_PIN = D6;

#define PIXEL_COUNT 16
#define PIXEL_TYPE WS2812B

// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
// example for more information on possible values.
Adafruit_NeoPixel colorStrip = Adafruit_NeoPixel(PIXEL_COUNT, PIXEL_PIN, PIXEL_TYPE);

// We have no config at this time for boxButton
// ::<Range Label>::<Range Value::
String configStringForCloud = "::::";

// We need to expose our current state as a Particle cloud String variable.
// ::<state as String>::
// e.g. ::on::
String stateStringForCloud;
String ON_STATE_VALUE = "on";
String OFF_STATE_VALUE = "off";

// Next display clear time. All messages are displayed only 
// momentarily and we can't block while doing so.
int nextDisplayClearTime = -1;
int DEFAULT_TEMPORARY_DISPLAY_TIME_MILLIS = 4000;

bool shouldConnectToParticleCloud = true;
bool networkConnected = false;

int previousLaunchButton = LOW;

// If set, will make this device 'compliant' to this event such that if
// a 'true' event is published, this device will turn on, if a 'false'
// event is published, this device will turn off.
bool SHOULD_SUBSCRIBE_TO_HOUSE_WARNING_EVENT = true;

// This instructs the core to not connect to the
// Particle cloud until explicitly instructed to
// do so from within our service loop ... This is so the device
// has the ability to operate offline.
SYSTEM_MODE(MANUAL);

bool firstLoop = true;

SerialDebugOutput debugOutput(57600);

void setup() {
    // SSD1306_SWITCHCAPVCC = generate display voltage from 3.3V internally
    display.begin(SSD1306_SWITCHCAPVCC);

    pinMode(LAUNCH_RELAY, OUTPUT);
    pinMode(LAUNCH_BUTTON, INPUT_PULLUP); // active low

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", stateStringForCloud);
    Particle.variable("config", configStringForCloud);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateStateFromCloud);
    Particle.function("updateConfig", updateConfigFromCloud);

    // A new device is coming online, time for clients to
    // synchronize. This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);

    colorStrip.begin();

    stateStringForCloud = renderStateStringForCloud(OFF_STATE_VALUE);

    if (SHOULD_SUBSCRIBE_TO_HOUSE_WARNING_EVENT) {
        Particle.subscribe("houseWarningOn", houseWarningOnHandler, ALL_DEVICES);
        Particle.subscribe("houseWarningOff", houseWarningOffHandler, ALL_DEVICES);
    }
}

void loop() {
    checkNetworkButton();
    checkLaunchButton();

    updateDisplayIfNecessary();

    firstLoop = false;
    delay(50); // save some trees
}

void checkNetworkButton() {
    if (digitalRead(LAUNCH_BUTTON) == LOW) { // ACTIVE LOW
        if (firstLoop) {
            shouldConnectToParticleCloud = false;
        } 
    }

    if (shouldConnectToParticleCloud) {
        connectToParticleCloud();
    }
}

void checkLaunchButton() {
    int currentLaunchButton = digitalRead(LAUNCH_BUTTON); // active LOW

    if (currentLaunchButton == LOW) {
        if (previousLaunchButton == HIGH) {
            // Falling edge detected

            if (digitalRead(LAUNCH_RELAY) == HIGH) {
                turnOff();
            } else {
                turnOn();
            }
        }
    }

    previousLaunchButton = currentLaunchButton;
}

void turnOn() {

    updateStateValue(ON_STATE_VALUE);

    updateColorStrip(0, 50, 0); // green

    digitalWrite(LAUNCH_RELAY, HIGH);
}

void turnOff() {

    updateStateValue(OFF_STATE_VALUE);

    updateColorStrip(50, 0, 0); // red

    digitalWrite(LAUNCH_RELAY, LOW);
}

// Ignoring
int updateConfigFromCloud(String _newRangeString) {
    return 1;
}

// Incoming will look like: ::on::
int updateStateFromCloud(String _newStateString) {
    publishParticleLog("Incoming call to update State to '" + _newStateString + "'.");

    int endIndex = _newStateString.indexOf("::", 2);
    String requestedState = _newStateString.substring(2, endIndex);

    if (requestedState == ON_STATE_VALUE) {
        turnOn();
    } else {
        turnOff();
    }

    return 1;
}

void updateStateValue(String _newStateValue) {

    // So it's available as Particle Cloud variable.
    stateStringForCloud = renderStateStringForCloud(_newStateValue);

    publishParticleLog("State set to '" + _newStateValue + "'.");

    // We publish so the remote client can confirm their change
    // wa successful
    publishStateUpdateEvent(String(_newStateValue));
}

String renderStateStringForCloud(String state) {
    return "::" + String(state) + "::";
}

void displayIdleText() {

    if (digitalRead(LAUNCH_RELAY) == LOW) {
        displayText("Button is OFF");
    } else {
        displayText("Button is ON");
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

void publishStateUpdateEvent(String state) {
    // clients need to update their state representation
    // for this particle!
    Particle.publish("rbState",
                     "rbState" + renderStateStringForCloud(state),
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

void houseWarningOnHandler(const char *event, const char *data) {
    turnOn();
}

void houseWarningOffHandler(const char *event, const char *data) {
    turnOff();
}