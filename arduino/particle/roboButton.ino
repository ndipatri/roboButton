#include <neopixel.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>

// These represent the various hardware flavors I've built so far.
// They're all based on same Particle Photon, but vary slightly based on
// what's attached.
#define BLUE_BUTTON 0
#define BOX_BUTTON 0
#define PURPLE_BUTTON 1

// If using software SPI (the default case):
// boxButton
#if   BOX_BUTTON
    Adafruit_SSD1306 display(D0, D1, D2, D4, D3);
#elif BLUE_BUTTON
    // use hardware SPI for OLED display
    Adafruit_SSD1306 display(D3, D5, D4);
#endif

#define NUMFLAKES 10
#define XPOS 0
#define YPOS 1
#define DELTAY 2

#define LOGO16_GLCD_HEIGHT 16
#define LOGO16_GLCD_WIDTH  16

#if (SSD1306_LCDHEIGHT != 64)
    #error("Height incorrect, please fix Adafruit_SSD1306.h!");
#endif

#if   BLUE_BUTTON
  int BUTTON = D0;
  int RELAY = D1;
  int PIXEL_PIN = D2;

  int RELAY_ALT = NULL;

#elif BOX_BUTTON
  int BUTTON = D5;
  int RELAY = D7;
  int PIXEL_PIN = D6;

  int RELAY_ALT = NULL;

#elif PURPLE_BUTTON
  int BUTTON = D5;
  int RELAY = D6;
  int PIXEL_PIN = D7;

  int RELAY_ALT = D0;

#endif

// used for momentary_alt mode

// This is the PIN we will be toggling
int RELAY_TO_TOGGLE = RELAY;

boolean first = true;

// valid state values
String BUTTON_STATE_ON = "on";
String BUTTON_STATE_OFF = "off";
String BUTTON_STATE_DISABLED = "disabled";

// this mode allows you to momentarily actuate something
String BUTTON_MODE_MOMENTARY = "momentary";

// normal button
String BUTTON_MODE_SPST = "spst";

// this mode triggers a secondary output pin after triggering the
// main relay
String BUTTON_MODE_MOMENTARY_ALT = "momentary_alt";

// If your RoboButton is attached to something dangerous, you would want
// this flag to be true... so that if it's disabled by the cloud,
// this button will not work until it able to read this value When
// upon connection.
#define DISABLE_BUTTON_UNTIL_CONNECTED_TO_PARTICLE_CLOUD 0

#define PIXEL_COUNT 16
#define PIXEL_TYPE WS2812B

// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
// example for more information on possible values.
Adafruit_NeoPixel colorRing = Adafruit_NeoPixel(PIXEL_COUNT, PIXEL_PIN, PIXEL_TYPE);

// The current state of this button.
//
// :: <state> :: <mode> ::
#if   BLUE_BUTTON
    String currentCompositeState = "::" + BUTTON_STATE_OFF + "::" + BUTTON_MODE_SPST + "::";

#elif BOX_BUTTON
    String currentCompositeState = "::" + BUTTON_STATE_OFF + "::" + BUTTON_MODE_SPST + "::";

#elif PURPLE_BUTTON
    String currentCompositeState = "::" + BUTTON_STATE_OFF + "::" + BUTTON_MODE_MOMENTARY_ALT + "::";

#endif

// Every service loop we need to know if our
// state has changed from previous service loop.
String previousCompositeState = currentCompositeState;

// Records actual toggle button position (HIGH or LOW);
// Note this is different that the current state of
// this roboButton. (e.g. "on" or "off")
int previousButtonPosition = HIGH;

// If great than 0, this defines a future time when display
// should be cleared.
int displayClearTime = -1;

// This instructs the core to not connect to the
// Particle cloud until explicitly instructed to
// do so...
SYSTEM_MODE(SEMI_AUTOMATIC);

void setup() {
    Serial.begin(115200);

    pinMode(RELAY, OUTPUT);

    #if   BLUE_BUTTON
        pinMode(BUTTON, INPUT_PULLDOWN);
        display.begin(SSD1306_SWITCHCAPVCC);

    #elif BOX_BUTTON
        pinMode(BUTTON, INPUT_PULLUP);
        display.begin(SSD1306_SWITCHCAPVCC);

    #elif PURPLE_BUTTON
        pinMode(BUTTON, INPUT_PULLDOWN);
        pinMode(RELAY_ALT, OUTPUT);

    #endif

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", currentCompositeState);

    // Remote Particle Cloue clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateCompositeState);

    // A new device is coming online, time for clients to
    // re-up!  This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);

    colorRing.begin();
}

void loop() {

    #if PLATFORM_ID == 6 // Photon
        if (!WiFi.hasCredentials()) {
            displayText("Setup WiFi");
            delay(200);

            if (DISABLE_BUTTON_UNTIL_CONNECTED_TO_PARTICLE_CLOUD) return;
        } else
        if (WiFi.connecting()) {
            displayText("Connecting ...");
            delay(200);

            if (DISABLE_BUTTON_UNTIL_CONNECTED_TO_PARTICLE_CLOUD) return;
        }

        if (!Particle.connected()) {

            // notice here we block all operation of the button
            // until we get a connection to Particle cloud...
            connectToCloud(); // blocking call
            delay(200);

            publishParticleLog("connected to cloud");

            if (DISABLE_BUTTON_UNTIL_CONNECTED_TO_PARTICLE_CLOUD) return;
        } else {
            String wifiSSID = WiFi.SSID();
            displayText("net:" + wifiSSID.substring(0, 20));
        }

    #elif PLATFORM_ID == 10 // Electron
        if (Cellular.connecting()) {
            displayText("Connecting ...");
        } else
        if (!Particle.connected()) {
              connectToCloud(); // blocking call
        }

    #endif

    // Clean up any messages only meant to be displayed briefly.
    if (displayClearTime > 0 && displayClearTime < ((int)Time.now())) {
        clearDisplay();
        displayClearTime = -1;

        displayCurrentState();
    }

    int currentButtonPosition = digitalRead(BUTTON);

    String currentState = getState();
    String previousState = getPreviousState();

    // Look for state change due to local input ...

    #if   BOX_BUTTON
        // FALLING EDGE DETECTION
        int CURRENT_VALUE = LOW;
        int PREVIOUS_VALUE = HIGH;

    #elif BLUE_BUTTON || PURPLE_BUTTON
        // RISING EDGE DETECTION
        int CURRENT_VALUE = HIGH;
        int PREVIOUS_VALUE = LOW;

    #endif

    if (currentButtonPosition == CURRENT_VALUE &&
        previousButtonPosition == PREVIOUS_VALUE &&

        !currentState.equals(BUTTON_STATE_DISABLED)) {
        // local change requsted - assume it's a toggle button

        publishParticleLog("toggling");
        currentState = currentState.equals(BUTTON_STATE_ON) ? BUTTON_STATE_OFF : BUTTON_STATE_ON;
        setState(currentState);
    }

    String currentMode = getMode();
    String previousMode = getPreviousMode();

    // Now decide how to change state of button ...
    if (currentState.equals(BUTTON_STATE_DISABLED)) {

        // button disabled ... ignore any local or remote state change
        if (!previousState.equals(BUTTON_STATE_DISABLED)) {
            changeButtonState(BUTTON_STATE_DISABLED);
        }
    } else

    if (!currentMode.equals(previousMode)) {
        changeButtonState(BUTTON_STATE_OFF);
    } else

    // check for remote changes from a Particle Cloud client.
    if (first || !previousState.equals(currentState)) {
        if (first && currentMode.equals(BUTTON_MODE_MOMENTARY_ALT)) {
            // the very first time, we want to trigger the alt relay
            // first
            publishParticleLog("initialize alt relay");

            momentaryAltStateChange();
        }

        first = false;

        if (currentState.equals(BUTTON_STATE_OFF)) {
            publishParticleLog("off.. spst");
            changeButtonState(currentState);
        } else {
            if (currentMode.equals(BUTTON_MODE_SPST)) {
                publishParticleLog("on.. spst");
                changeButtonState(currentState);
            } else
            if (currentState.equals(BUTTON_STATE_ON) && currentMode.equals(BUTTON_MODE_MOMENTARY)) {
                publishParticleLog("on.. momentary");

                momentaryStateChange();
            } else {
                #if PURPLE_BUTTON
                    if (currentState.equals(BUTTON_STATE_ON) && currentMode.equals(BUTTON_MODE_MOMENTARY_ALT)) {
                        publishParticleLog("on.. momentary_alt");

                        momentaryStateChange();

                        delay(1000);

                        momentaryAltStateChange();
                    }
                #endif
            }
        }
    }

    previousCompositeState = currentCompositeState;
    previousButtonPosition = currentButtonPosition;

    delay(200); // save some trees
}

void connectToCloud() {

    // turn off button as we're no
    // longer on the network...
    setState(BUTTON_STATE_OFF);
    updateRelayState();

    delay(1000); // give light ring time to update.

    updateColorRing(50,0,50); // magenta
    delay(3000); // give light ringt time to update.

    displayText("Connecting ...");
    Particle.connect(); // blocking call
}

// assumed to be either BUTTON_STATE_ON or BUTTON_STATE_OFF
void momentaryStateChange() {

    String state = getState();

    changeButtonState(BUTTON_STATE_ON);

    delay(500);

    changeButtonState(BUTTON_STATE_OFF);
}

void momentaryAltStateChange() {
    RELAY_TO_TOGGLE = RELAY_ALT;

    momentaryStateChange();

    RELAY_TO_TOGGLE = RELAY;
}

void changeButtonState(String _state) {

    setState(_state);
    displayCurrentState();
    updateLights();
    updateRelayState();
    publishCompositeStateEvent();
}

void updateLights() {
    String state = getState();

    if (state.equals(BUTTON_STATE_DISABLED)) {
        updateColorRing(0,0,50);
    } else
    if (state.equals(BUTTON_STATE_ON)) {
        updateColorRing(0,50,0);
    } else
    if (state.equals(BUTTON_STATE_OFF)) {
        updateColorRing(50,0,0);
    }
}

void updateRelayState() {

    String state = getState();

    if (state.equals(BUTTON_STATE_ON)) {
        digitalWrite(RELAY_TO_TOGGLE, HIGH);
    } else {
        digitalWrite(RELAY_TO_TOGGLE, LOW);
    }
}

void publishCompositeStateEvent() {
    // clients need to update their state representation
    // for this particle!
    Particle.publish("rbState",
                     "rbState" + currentCompositeState,
                     60,
                     PUBLIC);
}

void publishParticleLog(String log) {
    #if PLATFORM_ID == 6 // Photon
      Particle.publish("rbState",
                       "rbLog::" + log,
                       60,
                       PUBLIC);
    #endif

    Serial.println(log);
}

int updateCompositeState(String _compositeState) {

    // we assume during the next service loop, this
    // change will be used.
    currentCompositeState = _compositeState;

    return 1;
}

void updateColorRing(int red, int green, int blue) {
    for(int i=0 ; i<PIXEL_COUNT ; i++){
        // pixels.Color takes RGB values, from 0,0,0 up to 255,255,255
        delay(30);
        colorRing.setPixelColor(i, colorRing.Color(red,green,blue)); // Moderately bright green color.

        colorRing.show(); // This sends the updated pixel color to the hardware.
    }
}

String getState() {
  return getCompositeValue(currentCompositeState, 1);
}

String getPreviousState() {
  return getCompositeValue(previousCompositeState, 1);
}

void setState(String _state) {
  return setCompositeValue(1, _state);
}

String getPreviousMode() {
  return getCompositeValue(previousCompositeState, 2);
}

String getMode() {
  return getCompositeValue(currentCompositeState, 2);
}

void setMode(String _mode) {
  return setCompositeValue(2, _mode);
}
// 1 yields first value, etc.
// we're parsing :: <state1> :: <state2> ::
String getCompositeValue(String state, int valueIndex) {

    int startIndex = 0;
    int endIndex = 0;
    for (int index=0; index<valueIndex; index++) {
        startIndex = endIndex+2;
        endIndex = state.indexOf("::", startIndex);
    }

    return state.substring(startIndex, endIndex);
}

// 1 yields insert into first value, etc.
// we're inserting within :: <state1> :: <state2> ::
void setCompositeValue(int valueIndex, String newValue) {

    int startIndex = 0;
    int endIndex = 0;
    for (int index=0; index<valueIndex; index++) {
        startIndex = endIndex+2;
        endIndex = currentCompositeState.indexOf("::", startIndex);
    }

    currentCompositeState = currentCompositeState.substring(0, startIndex) +
                            newValue +
                            currentCompositeState.substring(endIndex);
}

void displayText(String body) {
    displayText(body, -1);
}

void displayText(String body, long durationSeconds) {
    #if BLUE_BUTTON || BOX_BUTTON
        display.clearDisplay();
        display.setTextColor(WHITE);
        display.setTextSize(2);
        display.setCursor(0,16);

        display.print("RoboButton");

        display.setTextSize(1);
        display.setCursor(0,8*5);
        display.print(body);

        display.display();

        if (durationSeconds > 0) {
          displayClearTime = Time.now() + durationSeconds;
        }
    #endif
}

void clearDisplay() {
    #if BLUE_BUTTON || BOX_BUTTON
        display.clearDisplay();
    #endif
}

void displayCurrentState() {
    displayText(getState());
}
