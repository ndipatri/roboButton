int BUTTON = D0;
int RELAY = D1;
int LED = D7;

// valid state values
String BUTTON_STATE_ON = "on";
String BUTTON_STATE_OFF = "off";
String BUTTON_STATE_DISABLED = "disabled";

// :: <autoMode> :: <associatedBeaconId> :: <state> ::
String compositeState = "::false::::off::";

// Records actual toggle button position (HIGH or LOW);
// Note this is different that the current state of
// this roboButton. (e.g. "on" or "off")
int previousButtonPosition;

void setup() {

    pinMode(LED, OUTPUT);               // sets pin as output
    pinMode(RELAY, OUTPUT);               // sets pin as output
    pinMode(BUTTON, INPUT_PULLDOWN);      // sets pin as input

    Particle.variable("state", compositeState);
    Particle.function("updateState", updateCompositeState);

    // A new particle is coming online, time for clients to
    // re-up!
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);
}

void loop() {

    String state = getState();

    // Process local input
    if (!state.equals(BUTTON_STATE_DISABLED)) {

        int currentButtonPosition = digitalRead(BUTTON);
        if (previousButtonPosition != currentButtonPosition) {
            toggleState();
        }

        previousButtonPosition = currentButtonPosition;
    }

    delay(200); // save some trees
}

int updateCompositeState(String _compositeState) {

    compositeState = _compositeState;

    publishCompositeStateEvent();
    updateRelayState();

    return 1;
}

// assumed to be either BUTTON_STATE_ON or BUTTON_STATE_OFF
void toggleState() {

    String state = getState();

    if (state.equals(BUTTON_STATE_ON)) {
        setState(BUTTON_STATE_OFF);
    } else {
        setState(BUTTON_STATE_ON);
    }

    publishCompositeStateEvent();
}

void publishCompositeStateEvent() {
    // clients need to update their state representation
    // for this particle!
    Particle.publish("rbState",
                     "rbState" + compositeState,
                     60,
                     PUBLIC);
}

void updateRelayState() {

    String state = getState();

    if (state.equals(BUTTON_STATE_ON)) {
        digitalWrite(RELAY, HIGH);
        digitalWrite(LED, HIGH);
    } else {
        digitalWrite(RELAY, LOW);
        digitalWrite(LED, LOW);
    }
}

String getState() {
  return getCompositeValue(3);
}

void setState(String _state) {
  return setCompositeValue(3, _state);
}

// 1 yields first value, etc.
// we're parsing :: <autoMode> :: <associatedBeaconId> :: <state> ::
String getCompositeValue(int valueIndex) {

    int startIndex = 0;
    int endIndex = 0;
    for (int index=0; index<valueIndex; index++) {
        startIndex = endIndex+2;
        endIndex = compositeState.indexOf("::", startIndex);
    }

    return compositeState.substring(startIndex, endIndex);
}

// 1 yields insert into first value, etc.
// we're inserting within :: <autoMode> :: <associatedBeaconId> :: <state> ::
void setCompositeValue(int valueIndex, String newValue) {

    int startIndex = 0;
    int endIndex = 0;
    for (int index=0; index<valueIndex; index++) {
        startIndex = endIndex+2;
        endIndex = compositeState.indexOf("::", startIndex);
    }

    compositeState = compositeState.substring(0, startIndex) +
                     newValue +
                     compositeState.substring(endIndex);
}
