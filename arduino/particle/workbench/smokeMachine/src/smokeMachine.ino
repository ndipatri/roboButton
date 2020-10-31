int HEATER_RELAY = D7; 
int BLOWER_RELAY = D6; 

void setup() {

    pinMode(HEATER_RELAY, OUTPUT);
    pinMode(BLOWER_RELAY, OUTPUT);

    Particle.function("turnHeaterOn", turnHeaterOn);
    Particle.function("turnHeaterOff", turnHeaterOff);
    Particle.function("turnBlowerOn", turnBlowerOn);
    Particle.function("turnBlowerOff", turnBlowerOff);

    Particle.variable("heater", getHeaterState);
    Particle.variable("blower", getBlowerState);
}

void loop() {
    delay(100); // save some trees
}

int turnHeaterOn(String _ignore) {

    digitalWrite(HEATER_RELAY, HIGH);

    return 1;
}

int turnHeaterOff(String _ignore) {

    digitalWrite(HEATER_RELAY, LOW);

    return 1;
}

int turnBlowerOn(String _ignore) {

    digitalWrite(BLOWER_RELAY, HIGH);

    return 1;
}

int turnBlowerOff(String _ignore) {

    digitalWrite(BLOWER_RELAY, LOW);

    return 1;
}

String getHeaterState() {
    if (digitalRead(HEATER_RELAY) == HIGH) {
        return "on";
    } else {
        return "off";
    }
}

String getBlowerState() {
    if (digitalRead(BLOWER_RELAY) == HIGH) {
        return "on";
    } else {
        return "off";
    }
}