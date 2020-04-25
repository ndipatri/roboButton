#include <SPI.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <FreeMono12pt7b.h>
 
Adafruit_SSD1306 display = Adafruit_SSD1306(128, 32, &Wire);

#define LOGO_HEIGHT   16
#define LOGO_WIDTH    16
static const unsigned char PROGMEM logo_bmp[] =
{ B00000000, B11000000,
  B00000001, B11000000,
  B00000001, B11000000,
  B00000011, B11100000,
  B11110011, B11100000,
  B11111110, B11111000,
  B01111110, B11111111,
  B00110011, B10011111,
  B00011111, B11111100,
  B00001101, B01110000,
  B00011011, B10100000,
  B00111111, B11100000,
  B00111111, B11110000,
  B01111100, B11110000,
  B01110000, B01110000,
  B00000000, B00110000 };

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

// We need to expose our duty cycle as a Particle cloud String variable.
String dutyCycleString;

// If greater than 0, this defines a future time when the solenoid should
// change state
int nextSolenoidTransitionTime = -1;

// Total period of duty cycle.  If this value is 4 seconds and 
// duty cycle is .5, the solenoid would be on for 2 seconds and
// off for 2 seconds.
int DUTY_CYCLE_PERIOD_SECONDS = 4;

int DEFAULT_DUTY_CYCLE = 50;

int previousIncButton = LOW;
int previousDecButton = LOW;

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

    // TODO need to change this!
    display.display();
    delay(2000);

    // Clear the buffer.
    display.clearDisplay();
    display.display();

  display.drawBitmap(
    (display.width()  - LOGO_WIDTH ) / 2,
    (display.height() - LOGO_HEIGHT) / 2,
    logo_bmp, LOGO_WIDTH, LOGO_HEIGHT, 1);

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
    // synchronize. This presumably will prompt any listening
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
    if (firstLoop && (currentDecButton == HIGH || currentIncButton == HIGH)) {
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
    if (firstLoop || incChange || decChange) {
        firstLoop = false;

        if (incChange) {
            updateDutyCycle(min(getDutyCycle() + 1, 100));
        }
        if (decChange) {
            updateDutyCycle(max(getDutyCycle() - 1, 0));
        }

        publishParticleLog("Local dutyCycle changed to '" + String(getDutyCycle()) + "'.");
    }

    updateSolenoidState(getDutyCycle());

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

    displayText("Duty Cycle is '" + dutyCycleString + "' %");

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

// @return false if program loop should exit
void connectToParticleCloud() {

    if (!WiFi.hasCredentials()) {
        displayText("Please Setup WiFi");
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

    if (!Particle.connected()) {
        // notice here we block all operation of the button
        // until we get a connection to Particle cloud...
        displayText("Connecting ...");
        Particle.connect(); 
        delay(200);

        publishParticleLog("connected to cloud");
    }

    // resume service loop
    Particle.process();
}

void displayText(String text) {
    display.setTextSize(3);
    display.setTextColor(0x0000, 0xFFFF); // white fg, black bg
    display.setCursor(0,0);
    //display.cp437(true);         // Use full 256 char 'Code Page 437' font
    //display.setFont(&FreeMono12pt7b);
    display.println("A");
    display.display();
}

void publishParticleLog(String log) {
    Particle.publish("rbState",
                     "rbLog::" + log,
                     60,
                     PUBLIC);

    INFO(log);
}
