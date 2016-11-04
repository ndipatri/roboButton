int BUTTON = D0;
int RELAY = D1;
int LED = D7;

int autoModeEnabled;
String associatedBeaconId;

String BUTTON_STATE_ON = "on";
String BUTTON_STATE_OFF = "off";
String BUTTON_STATE_DISABLED = "disabled";

String state = BUTTON_STATE_OFF;

String name = "a roboButton";

// Records actual toggle button position (HIGH or LOW);
// Note this is different that the current state of
// this roboButton. (e.g. "on" or "off")
int previousButtonPosition;

void setup() {

    pinMode(LED, OUTPUT);               // sets pin as output
    pinMode(RELAY, OUTPUT);               // sets pin as output
    pinMode(BUTTON, INPUT_PULLDOWN);      // sets pin as input

    Particle.variable("autoMode", autoModeEnabled);
    Particle.variable("beaconId", associatedBeaconId);
    Particle.variable("state", state);
    Particle.variable("name", name);

    Particle.function("setAutoMode", setAutoMode);
    Particle.function("setBeaconId", setBeaconId);
    Particle.function("setState", setState);
    Particle.function("setName", setName);

    Particle.publish("rbStartup", NULL, 60, PRIVATE);
}


void loop() {

    // Process local input
    if (!state.equals(BUTTON_STATE_DISABLED)) {

        int currentButtonPosition = digitalRead(BUTTON);
        if (previousButtonPosition != currentButtonPosition) {
            toggleState();
        }

        previousButtonPosition = currentButtonPosition;
    }

    delay(200); // save power
}

void toggleState() {
    if (state.equals(BUTTON_STATE_ON)) {
        state = BUTTON_STATE_OFF;
        updateRelayState();
    } else
    if (state.equals(BUTTON_STATE_OFF)) {
        state = BUTTON_STATE_ON;
        updateRelayState();
    }

    Particle.publish("rbState", NULL, 60, PRIVATE);
}

void updateRelayState() {
    if (state.equals(BUTTON_STATE_ON)) {
        digitalWrite(RELAY, HIGH);
        digitalWrite(LED, HIGH);
    } else {
        digitalWrite(RELAY, LOW);
        digitalWrite(LED, LOW);
    }
}

int setAutoMode(String enabledString) {
    if (enabledString.equals("true")) {
        autoModeEnabled = true;
    } else {
        autoModeEnabled = false;
    }

    Particle.publish("rbAutoMode", NULL, 60, PRIVATE);
    return 1;
}

int setBeaconId(String _associatedBeaconId) {
    associatedBeaconId = _associatedBeaconId;

    Particle.publish("rbAssociatedBeaconId", NULL, 60, PRIVATE);
    return 1;
}

int setName(String _name) {
    name = _name;

    Particle.publish("rbName", NULL, 60, PRIVATE);
    return 1;
}

int setState(String desiredState) {
    if (desiredState.equals(BUTTON_STATE_ON) || desiredState.equals(BUTTON_STATE_OFF) || desiredState.equals(BUTTON_STATE_DISABLED)) {
        state = desiredState;
        updateRelayState();

        Particle.publish("rbState", NULL, 60, PRIVATE);

        return 1;
    } else {
        return 0;
    }
}
