#include <SPI.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <FreeMono12pt7b.h>
 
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
int SOLENOID_1 = D4; // Will be set to DIGITAL_OUT
int SOLENOID_2 = D7; // Will be set to DIGITAL_OUT

int NETWORK_BUTTON = D2; // Tie low to trigger

int REGISTER_BUTTON = D3; // Tie low to trigger

// Total period of duty cycle.  If this value is 4 seconds and 
// duty cycle is .5, the solenoid would be on for 2 seconds and
// off for 2 seconds.
int DUTY_CYCLE_PERIOD_MILLIS = 4000;
int DEFAULT_DUTY_CYCLE = 50;

// How long, after which, a button press is considered 'LONG'
int LONG_PRESS_MILLIS = 1000;

// We need to expose our duty cycle as a Particle cloud String variable.
String dutyCycleStringForCloud;

// If greater than 0, this defines a future time when the solenoid should
// change state
int nextSolenoidTransitionTime = -1;

// Next display clear time. All messages are displayed only 
// momentarily and we can't block while doing so.
int nextDisplayClearTime = -1;
int DEFAULT_TEMPORARY_DISPLAY_TIME_MILLIS = 3000;

// If 0, no local change is being requested: neigher INC or DEC button
// is being pressed.
// If +1, the INC button is being pressed.
// if -1, the DEC button is being pressed.
int changeDirection = 0;

// How long it has been since an INC/DEC button press has resulted in
// a value update.  This is useful, for example, when we are
// holding down the button for 'repeat' updates.
int lastValueUpdateMillis = -1;

int lastRegisterButtonPressMillis = -1;
int previousRegisterButton = LOW;

// The position of the 'active' button.  It is assumed INC and DEC
// buttons are mutually exclusive (e.g. 2 pole rocker switch)
int previousButtonPosition = LOW;

// NET button is acive LOW
bool shouldConnectToParticleCloud = true;
bool networkConnected = false;

// index by 0
int REGISTER_COUNT = 5;
char *registerLabels[] = {"Inhale Sec", 
                          "I/E Ratio",
                          "BPM",
                          "Tidal Vol",
                          "Vent Time"};

// This is where we store WHICH register is current 
int CURRENT_REGISTER_POSITION = REGISTER_COUNT;

// This instructs the core to not connect to the
// Particle cloud until explicitly instructed to
// do so from within our service loop ... This is so the device
// has the ability to operate offline.
SYSTEM_MODE(MANUAL);

bool firstLoop = true;

// Pressure Sensor
#define _SFM4100_I2C_ADDR_ 0x01 //I2C address!
#define _SFM4100_DATAREQ_ 0xF1
#define CRC_POLYNOMIAL 0x131
int nextPressureCheckTimeMillis = -1;
int PRESSURE_CHECK_INTERVAL_MILLIS = 5000;
int latestPressurePSIValue = 0;

SerialDebugOutput debugOutput(57600);

void setup() {
    Wire.begin();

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

    pinMode(SOLENOID_1, OUTPUT);
    pinMode(SOLENOID_2, OUTPUT);

    pinMode(INC_BUTTON, INPUT_PULLDOWN);
    pinMode(DEC_BUTTON, INPUT_PULLDOWN);

    pinMode(NETWORK_BUTTON, INPUT_PULLUP);
    pinMode(REGISTER_BUTTON, INPUT_PULLUP);

    // Remote Particle Cloud clients can retrieve this variable
    // while this device is connected.
    Particle.variable("state", dutyCycleStringForCloud);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("updateState", updateDutyCycleFromCloud);

    // A new device is coming online, time for clients to
    // synchronize. This presumably will prompt any listening
    // Particle Cloud client to get a list of all connected
    // devices.
    Particle.publish("rbSOTW", "rbSOTW", 60, PUBLIC);
}

void loop() {
    checkNetworkButton();
    checkRegisterButton();

    checkForLocalValueChange();

    updateSolenoidState(calculateSolenoidDutyCycle());

    checkPressureSensor();

    clearDisplayIfNecessary();

    firstLoop = false;
    delay(50); // save some trees
}

void checkPressureSensor() {
    int now = millis();

    if (nextPressureCheckTimeMillis < 0 || now - nextPressureCheckTimeMillis >= 0) {
        latestPressurePSIValue = readPressureFromSensor();

        if (latestPressurePSIValue > 60000) {
            // throw out.. Not sure where this is coming from
            return;
        }
        displayText("Pressure  is " + String(latestPressurePSIValue));

        nextPressureCheckTimeMillis = now + PRESSURE_CHECK_INTERVAL_MILLIS; 
    }
}


int calculateSolenoidDutyCycle() {
    // TODO .. presumably, this would take all 5 register values and the 
    // latest pressure sensor reading and use them to calculate the 
    // duty cycle of each solenoid

    return getCurrentRegisterValue();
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

void checkRegisterButton() {
    int currentRegisterButton = digitalRead(REGISTER_BUTTON); // active low

    if (currentRegisterButton == LOW) {
        if (previousRegisterButton == HIGH) {
            // Falling edge detected
            lastRegisterButtonPressMillis = millis();

            displayCurrentRegister();
        } else {
            // Level detected, see if we've held it long enough
            if (millis() - lastRegisterButtonPressMillis >= LONG_PRESS_MILLIS) {
                lastRegisterButtonPressMillis = millis();

                selectNextRegister();
                displayCurrentRegister();
            }
        }
    }
    previousRegisterButton = currentRegisterButton;;
}

void selectNextRegister() {
    int currentRegister = getCurrentRegister();
    currentRegister += 1;
    if (currentRegister == REGISTER_COUNT) {
        currentRegister = 0;    
    }

    setCurrentRegister(currentRegister);
}

void setCurrentRegister(int currentRegister) {
    EEPROM.write(CURRENT_REGISTER_POSITION, currentRegister);
}

int getCurrentRegister() {
    uint8_t value;
    EEPROM.get(CURRENT_REGISTER_POSITION, value);
    if(value == 0xFF) {
        // EEPROM was empty -> initialize value
        value = 0;
    }

    return value;
}

void checkForLocalValueChange() {
    // Detect local change requests...
    int currentIncButton = digitalRead(INC_BUTTON);
    int currentDecButton = digitalRead(DEC_BUTTON);

    if (currentIncButton == HIGH) {
        changeDirection = +1;
    } else 
    if (currentDecButton == HIGH) {
        changeDirection = -1;
    }

    // It is assumed INC and DEC buttons are mutually exclusive 
    // (e.g. 2 pole rocker switch.. For this reason, we can
    // treat them as a single input
    int currentButtonPosition;
    if (changeDirection > 0) {
        currentButtonPosition = currentIncButton;
    } else {
        currentButtonPosition = currentDecButton;
    }

    int changeReqValue = 0;
    if (currentButtonPosition == HIGH) {
        if (previousButtonPosition == LOW) {
            // Rising edge detected
            changeReqValue = changeDirection;    
            lastValueUpdateMillis = millis();
        } else {
            // Level detected, see if we've held it long enough
            if (millis() - lastValueUpdateMillis >= LONG_PRESS_MILLIS) {
                changeReqValue = changeDirection * 5;    
                lastValueUpdateMillis = millis();
            }
        }
    }
    previousButtonPosition = currentButtonPosition;

    if (changeReqValue > 0) {
        updateRegisterValue(min(getCurrentRegisterValue() + changeReqValue, 100));
    } else
    if (changeReqValue < 0) {
        updateRegisterValue(max(getCurrentRegisterValue() + changeReqValue, 0));
    }
}

int getCurrentRegisterValue() {
    uint8_t value;
    EEPROM.get(getCurrentRegister(), value);
    if(value == 0xFF) {
        // EEPROM was empty -> initialize value
        value = DEFAULT_DUTY_CYCLE;
    }

    return value;
}

int updateDutyCycleFromCloud(String _newDutyCycleString) {
    publishParticleLog("Incoming call to update dutyCycle to '" + _newDutyCycleString + "'.");

    // HACK ALERT
    // Incoming will look like: ::on::44::
   _newDutyCycleString = _newDutyCycleString.substring(_newDutyCycleString.indexOf("on")+2);

    return updateRegisterValue(getDutyCycleFromString(_newDutyCycleString));
}

int updateRegisterValue(int _newRegisterValue) {
    if (_newRegisterValue > 100) _newRegisterValue = 100;
    if (_newRegisterValue < 0) _newRegisterValue = 0;

    EEPROM.write(getCurrentRegister(), _newRegisterValue);

    // So it's available as Particle Cloud variable.
    dutyCycleStringForCloud = renderDutyCycleStringForCloud(_newRegisterValue);

    displayCurrentRegister();

    publishParticleLog("Register value changed to '" + String(_newRegisterValue) + "'.");

    publishStateUpdateEvent(_newRegisterValue);

    return 1;
}

void displayCurrentRegister() {
    displayText(String(registerLabels[getCurrentRegister()]) + " is " + String(getCurrentRegisterValue()) + "%");
}

// :: <dutyCycle> ::
int getDutyCycleFromString(String dutyCycleString) {
    int endIndex = dutyCycleString.indexOf("::", 2);

    return dutyCycleString.substring(2, endIndex).toInt();
}

String renderDutyCycleStringForCloud(int dutyCycle) {
    return "::on::" + String(dutyCycle) + "::";
}

void updateSolenoidState(int _dutyCycle) {

    int solenoidState = digitalRead(SOLENOID_1);

    int now = millis();
    if (nextSolenoidTransitionTime < 0) {
        // First loop for the solenoid.
        nextSolenoidTransitionTime = now;
    } else {

        // More than likely, we will be slightly over when we were supposed to
        // change solenoid state.
        int howFarOverOurEdgeMillis = now - nextSolenoidTransitionTime;
        if (howFarOverOurEdgeMillis > 0) {

            int millsOfOnTimeInCycle = (((float)_dutyCycle) / 100.0) * DUTY_CYCLE_PERIOD_MILLIS;

            if (solenoidState == LOW) {
                digitalWrite(SOLENOID_1, HIGH);

                // TODO for now.. eventually this would need its own 'updateSolenoidState()'
                // function
                digitalWrite(SOLENOID_2, LOW);

                nextSolenoidTransitionTime = now + millsOfOnTimeInCycle - howFarOverOurEdgeMillis;
            } else {
                digitalWrite(SOLENOID_1, LOW);

                // TODO for now.. eventually this would need its own 'updateSolenoidState()'
                // function
                digitalWrite(SOLENOID_2, HIGH);

                nextSolenoidTransitionTime = now + DUTY_CYCLE_PERIOD_MILLIS - millsOfOnTimeInCycle - howFarOverOurEdgeMillis;
            }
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
        Particle.connect(); 
        delay(200);

        publishParticleLog("connected to cloud");
    } else {
        if (!networkConnected) {
            displayText("Connected.");
            networkConnected = true;
        }
    }

    // resume service loop
    Particle.process();
}

void clearDisplayIfNecessary() {
    if (nextDisplayClearTime > 0 && nextDisplayClearTime < millis()) {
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

    nextDisplayClearTime = millis() + DEFAULT_TEMPORARY_DISPLAY_TIME_MILLIS;
}

void publishParticleLog(String log) {
    Particle.publish("rbState",
                     "rbLog::" + log,
                     60,
                     PUBLIC);

    INFO(log);
}

void publishStateUpdateEvent(int dutyCycle) {
    // clients need to update their state representation
    // for this particle!
    Particle.publish("rbState",
                     "rbState" + renderDutyCycleStringForCloud(dutyCycle),
                     60,
                     PUBLIC);
}

int readPressureFromSensor() {
    uint8_t flowData[2];
    uint8_t checkSum;
  
    //Request a measurement
    Wire.beginTransmission(_SFM4100_I2C_ADDR_);
  
    //Request data
    Wire.write(_SFM4100_DATAREQ_);
  
    //Close the request
    Wire.endTransmission();
  
    //Now read a response
    Wire.requestFrom(_SFM4100_I2C_ADDR_, 3);
    flowData[0] = Wire.read();
    flowData[1] = Wire.read();
    checkSum = Wire.read();
    
    //Do the checksum
    if (checkCRC(flowData, 0x02, checkSum)) {
        return flowData[1] | (flowData[0] << 8);
    } else {
        return -1;
    }
}

boolean checkCRC(uint8_t data[], uint8_t nBytes, uint8_t checkSum) {
    uint8_t crc = 0;
    uint8_t byteCount;
  
    for (byteCount=0;byteCount < nBytes;byteCount++) {
        crc ^= (data[byteCount]);
    
        for (uint8_t bit = 8; bit > 0; --bit) {
            if (crc & 0x80) {
                crc = (crc << 1) ^ CRC_POLYNOMIAL;
            }
            else {
                crc = (crc << 1);
            }
        }
    }
  
    if (crc != checkSum) {
        return false;
    }
  
    return true;
}