#include <Adafruit_IO_Client.h>
#include "adafruit-ina219.h"
#include "LIS3DH.h"

// The current meter we will use to determine when battery needs to be
// recharged.
Adafruit_INA219 powerMeter;

// We use this to detect if the device is being tampered
LIS3DHI2C tamperMeter(Wire, 0, WKP);

// This can be retrieved from https://io.adafruit.com/ndipatri/profile
// (or if you aren't ndipatri, you can create an account for free)

// If you check in this code WITH this KEY defined, it will be detected by IO.Adafruit
// and the WILL DISABLE THIS KEY!!!  So please delete value below before checking in!
// ***************** !!!!!!!!!!!!!! **********
#define AIO_KEY "aio_JoMr00kdMmHmijFHpAGHHI1tdMvA" // Adafruit IO AIO Key
// ***************** !!!!!!!!!!!!!! **********

TCPClient client; // TCP Client used by Adafruit IO library

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint.. 
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);

// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/coopertownOccupiedT1
Adafruit_IO_Feed coopertownOccupiedFeed = aioClient.getFeed("coopertownOccupiedT1");
Adafruit_IO_Feed coopertownTamperFeed = aioClient.getFeed("coopertownTamperT1");
Adafruit_IO_Feed coopertownVoltageFeed = aioClient.getFeed("coopertownVoltageT1");

// The sensor is configured NC (normally closed)
int MOTION_SENSOR_INPUT_PIN = D6; 

// We want to indicate when we are actively listening to sensor input
int MOTION_LISTENING_LED_OUTPUT_PIN = D7; 

long lastMotionTimeMillis = -1L;

long MOTION_POLL_DURATION_MINUTES = 1;

bool isMotionDetected = false;
bool isTamperDetected = false;

void setup() {

    Serial.begin(115200);

    // For accelerometer
	Wire.setSpeed(CLOCK_SPEED_100KHZ);
	Wire.begin();
	LIS3DHConfig config;
	config.setAccelMode(LIS3DH::RATE_100_HZ);
	bool setupSuccess = tamperMeter.setup(config);

    powerMeter.begin();
    powerMeter.setCalibration_16V_400mA();

    Particle.variable("minutesSinceLastMotion", minutesSinceLastMotion);

    pinMode(MOTION_SENSOR_INPUT_PIN, INPUT_PULLUP);
    pinMode(MOTION_LISTENING_LED_OUTPUT_PIN, OUTPUT);

    isMotionDetected = (digitalRead(MOTION_SENSOR_INPUT_PIN) == LOW); 
    coopertownOccupiedFeed.send(isMotionDetected); 
    coopertownTamperFeed.send(isTamperDetected); 
}

void loop() {

    if (!PLATFORM_ARGON && !PLATFORM_BORON) {
        Particle.publish("TERMINAL", "Must be run on Argon or Boron", 60, PUBLIC);

        delay(60000);
        return;
    }

    if (PLATFORM_ARGON) {
        Particle.publish("activityReport", "awake", 60, PUBLIC);
    }

    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, HIGH);

    long startTime = millis();

    // stay awake until we hear motion or we reach MOTION_POLL_DURATION_MINUTES
    bool isMotionDetectedNow = false;
    bool isTamperDetectedNow = false;
    while(!isTamperDetectedNow &&
          !isMotionDetectedNow && 
          ((millis() - startTime) < (MOTION_POLL_DURATION_MINUTES*60000))) {

        isMotionDetectedNow = digitalRead(MOTION_SENSOR_INPUT_PIN) == LOW;
        if (isMotionDetectedNow) {
            if (PLATFORM_ARGON) {
                Particle.publish("activityReport", "motionDetected", 60, PUBLIC);
            }

            lastMotionTimeMillis = millis();
        }

        isTamperDetectedNow = checkForTamper();
        if (isTamperDetectedNow) {
            if (PLATFORM_ARGON) {
                Particle.publish("activityReport", "tamperDetected", 60, PUBLIC);
            }
        }

        // when triggered, motion sensor only indicates for 3 seconds...
        delay(500);
    }

    isMotionDetectedNow = digitalRead(MOTION_SENSOR_INPUT_PIN) == LOW;
    if (isMotionDetected != isMotionDetectedNow) {
        coopertownOccupiedFeed.send(isMotionDetectedNow); 
    }
    isMotionDetected = isMotionDetectedNow;

    // We wait for a moment then check again because likely anybody tampering 
    // would have first triggered motion detector
    isTamperDetectedNow = checkForTamper();
    if (isTamperDetected != isTamperDetectedNow) {
        coopertownTamperFeed.send(isTamperDetectedNow); 
    }
    isTamperDetected = isTamperDetectedNow;

    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, LOW);

    checkBattery();

    // see https://docs.particle.io/reference/device-os/firmware/boron/#sleep
    SystemSleepConfiguration config;
    config
        .mode(SystemSleepMode::STOP)
        .network(NETWORK_INTERFACE_CELLULAR)
        .flag(SystemSleepFlag::WAIT_CLOUD)
        .duration(2min);
    System.sleep(config);
}

int minutesSinceLastMotion() {
    return (int)((millis() - lastMotionTimeMillis)/60000L);
}

void checkBattery() {
    float shuntvoltage = powerMeter.getShuntVoltage_mV();
    float busvoltage = powerMeter.getBusVoltage_V();
    float loadvoltage = busvoltage + (shuntvoltage / 1000);

    coopertownVoltageFeed.send(loadvoltage); 
}

bool checkForTamper() {

    bool tampered = false;

    LIS3DHSample sample;
    if (tamperMeter.getSample(sample)) {
        int CALIBRATION_VALUE = 17000;
        int MOTION_THRESHOLD = 1500;

        int motionValue = abs(sample.x + sample.y + sample.z - CALIBRATION_VALUE);
        tampered = motionValue > MOTION_THRESHOLD;

        Serial.printlnf("tamperMeter: %s", tampered ? "motion" : "stationary" );
    } else {
        Serial.println("no sample");
    }

    return tampered;
}