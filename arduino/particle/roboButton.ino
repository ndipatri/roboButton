#include <neopixel.h>

int BUTTON = D0;
int RELAY = D1;
int LED = D7;

// valid state values
String BUTTON_STATE_ON = "on";
String BUTTON_STATE_OFF = "off";
String BUTTON_STATE_DISABLED = "disabled";

String BUTTON_MODE_MOMENTARY = "momentary";
String BUTTON_MODE_SPST = "spst";


#define PIXEL_PIN D2
#define PIXEL_COUNT 24
#define PIXEL_TYPE WS2812B

// When we setup the NeoPixel library, we tell it how many pixels, and which pin to use to send signals.
// Note that for older NeoPixel strips you might need to change the third parameter--see the strandtest
// example for more information on possible values.
Adafruit_NeoPixel colorRing = Adafruit_NeoPixel(PIXEL_COUNT, PIXEL_PIN, PIXEL_TYPE);

// The current state of this button.
//
// :: <state> :: <mode> ::
//
// where state = {on, off}
//       mode = {spst, momentary}
String currentCompositeState = "::" + BUTTON_STATE_OFF + "::" + BUTTON_MODE_SPST + "::";

// Every service loop we need to know if our
// state has changed from previous service loop.
String previousCompositeState = currentCompositeState;

// Records actual toggle button position (HIGH or LOW);
// Note this is different that the current state of
// this roboButton. (e.g. "on" or "off")
int previousButtonPosition = 0;

void setup() {

    pinMode(LED, OUTPUT);                 // sets pin as output
    pinMode(RELAY, OUTPUT);               // sets pin as output
    pinMode(BUTTON, INPUT_PULLDOWN);      // sets pin as input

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

    int currentButtonPosition = digitalRead(BUTTON);

    String currentState = getState();
    String previousState = getPreviousState();

    if (currentState.equals(BUTTON_STATE_DISABLED)) {

        // button disabled ... ignore any any local or remote state change
        if (!previousState.equals(BUTTON_STATE_DISABLED)) {
            changeButtonState(BUTTON_STATE_DISABLED);
        }
    } else

    // check for local button
    if (currentButtonPosition == HIGH && previousButtonPosition == LOW) {

        // local change requsted - assume it's a toggle button
        publishParticleLog("toggling");
        toggleState();

    } else

    // check for remote changes from a Particle Cloud client.
    if (!previousState.equals(currentState)) {

        if (currentState.equals(BUTTON_STATE_OFF)) {
            changeButtonState(currentState);
        } else {
            String mode = getMode();
            if (mode.equals(BUTTON_MODE_SPST)) {
                publishParticleLog("on.. spst");
                changeButtonState(currentState);
            } else
            if (currentState.equals(BUTTON_STATE_ON) && mode.equals(BUTTON_MODE_MOMENTARY)) {
                publishParticleLog("on.. momentary");
                momentaryStateChange();
            }
        }
    }

    previousCompositeState = currentCompositeState;
    previousButtonPosition = currentButtonPosition;

    delay(200); // save some trees
}

void toggleState() {

    String state = getState();

    setState(state.equals(BUTTON_STATE_ON) ? BUTTON_STATE_OFF : BUTTON_STATE_ON);
    updateLights();
    updateRelayState();
    publishCompositeStateEvent();
}

// assumed to be either BUTTON_STATE_ON or BUTTON_STATE_OFF
void momentaryStateChange() {

    String state = getState();

    changeButtonState(BUTTON_STATE_ON);

    delay(500);

    publishParticleLog("off.. momentary");
    changeButtonState(BUTTON_STATE_OFF);
}

void changeButtonState(String _state) {

    setState(_state);
    updateLights();
    updateRelayState();
    publishCompositeStateEvent();
}

void updateLights() {
    String state = getState();

    if (state.equals(BUTTON_STATE_DISABLED)) {
        digitalWrite(LED, LOW);
        updateColorRing(0,0,100);
    } else
    if (state.equals(BUTTON_STATE_ON)) {
        digitalWrite(LED, HIGH);
        updateColorRing(0,100,0);
    } else
    if (state.equals(BUTTON_STATE_OFF)) {
        digitalWrite(LED, LOW);
        updateColorRing(100,0,0);
    }
}

void updateRelayState() {

    String state = getState();

    if (state.equals(BUTTON_STATE_ON)) {
        digitalWrite(RELAY, HIGH);
    } else {
        digitalWrite(RELAY, LOW);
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

    Particle.publish("rbState",
                     "rbLog::" + log,
                     60,
                     PUBLIC);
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
