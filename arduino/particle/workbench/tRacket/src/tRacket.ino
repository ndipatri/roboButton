#include <Adafruit_IO_Client.h>
#include "adafruit-ina219.h"
#include "LIS3DH.h"
#include "google-maps-device-locator.h"

// see https://github.com/particle-iot/google-maps-device-locator#firmware-library-api
GoogleMapsDeviceLocator googleMapsLocator;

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
#define AIO_KEY "aio_veFI12ZLFiXpgbvoZOBeHUw4dJRu" // Adafruit IO AIO Key
// ***************** !!!!!!!!!!!!!! **********

TCPClient client; // TCP Client used by Adafruit IO library

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint.. 
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);

// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/coopertownOccupiedT1
Adafruit_IO_Feed coopertownOccupiedFeed = aioClient.getFeed("coopertownOccupiedT1");
Adafruit_IO_Feed coopertownTamperFeed = aioClient.getFeed("coopertownTamperT1");
Adafruit_IO_Feed coopertownRechargeFeed = aioClient.getFeed("coopertownRechargeT1");
Adafruit_IO_Feed coopertownLocationFeed = aioClient.getFeed("coopertownLocationT1");

// The sensor is configured NC (normally closed)
int MOTION_SENSOR_INPUT_PIN = D6; 

// We want to indicate when we are actively listening to sensor input
int MOTION_LISTENING_LED_OUTPUT_PIN = D7; 

// At this voltage, the battery should be recharged.
float BATTERY_CHARGE_THRESHOLD_VOLTS = 12.2;
bool batteryNeedsCharging = false;
double batteryVoltageLevel = 0.0;

// If a monitored value is triggered we latch it for this time period so
// external monitors have time to capture it
long TRIGGER_SUSTAIN_INTERVAL_MILLIS = 10000;

long lastTamperTimeMillis = -1L;
long lastMotionTimeMillis = -1L;

long MOTION_POLL_DURATION_MINUTES = 3;
long TAMPER_POLL_DURATION_MINUTES = 1;

void setup() {

    Serial.begin(115200);

    // This device is stationary.
    googleMapsLocator.withSubscribe(locationCallback).withLocateOnce();

    // For accelerometer
	Wire.setSpeed(CLOCK_SPEED_100KHZ);
	Wire.begin();
	LIS3DHConfig config;
	config.setAccelMode(LIS3DH::RATE_100_HZ);
	bool setupSuccess = tamperMeter.setup(config);

    powerMeter.begin();
    powerMeter.setCalibration_16V_400mA();

    Particle.variable("minutesSinceLastMotion", minutesSinceLastMotion);
    Particle.variable("batteryVoltageLevel", batteryVoltageLevel);

    pinMode(MOTION_SENSOR_INPUT_PIN, INPUT_PULLUP);
    pinMode(MOTION_LISTENING_LED_OUTPUT_PIN, OUTPUT);

    resetTamper();
    resetMotion();
    checkBattery(true);
}

void locationCallback(float lat, float lon, float accuracy) {
    coopertownLocationFeed.send("Location acquired: " + String(lat) + ", " + String(lon));
}

void loop() {

    googleMapsLocator.loop();

    if (PLATFORM_ID != PLATFORM_ARGON && PLATFORM_ID != PLATFORM_BORON) {
        Particle.publish("TERMINAL", "Must be run on Argon or Boron", 60, PUBLIC);

        delay(60000);
        return;
    }

    if (PLATFORM_ID == PLATFORM_ARGON) {
        Particle.publish("activityReport", "awake", 60, PUBLIC);
    }

    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, HIGH);

    long startTime = millis();

    // stay awake until we hear motion/tamper or we reach MOTION_POLL_DURATION_MINUTES
    bool isMotionDetectedNow = false;
    bool isTamperDetectedNow = false;
    while(!isTamperDetectedNow &&
          !isMotionDetectedNow && 
          ((millis() - startTime) < (MOTION_POLL_DURATION_MINUTES*60000))) {

        isTamperDetectedNow = checkForTamper();

        isMotionDetectedNow = checkForMotion();

        // when triggered, motion sensor only indicates for 3 seconds...
        // so our poll interval has to be at least twice as fast (Nyquist Interval!)
        delay(500);
    }
    
    if (isMotionDetectedNow) {

        // We need to make sure our motion wasn't triggered due to a tamper.
        startTime = millis();
        bool isTamperDetectedNow = false;
        while(!isTamperDetectedNow &&
              ((millis() - startTime) < (TAMPER_POLL_DURATION_MINUTES*60000))) {

            isTamperDetectedNow = checkForTamper();
            delay(500);
        }
    }

    // See if we need to clear our latches...
    if (isTamperDetected() && 
        (millis() - lastTamperTimeMillis) > TRIGGER_SUSTAIN_INTERVAL_MILLIS) {

        // It's been long enough, we can clear out this trigger    
        resetTamper();
    }

    if (isMotionDetected() && 
        (millis() - lastMotionTimeMillis) > TRIGGER_SUSTAIN_INTERVAL_MILLIS) {

        // It's been long enough, we can clear out this trigger    
        resetMotion();
    }

    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, LOW);

    checkBattery(false);

    if (PLATFORM_ID == PLATFORM_ARGON) {
        delay(20000);
    } else {
        // assume this is Boron.. PLATFORM_BORON didn't seem to work properly
        // see https://docs.particle.io/reference/device-os/firmware/boron/#sleep
        SystemSleepConfiguration config;
        config
            .mode(SystemSleepMode::STOP)
            .network(NETWORK_INTERFACE_CELLULAR)
            .flag(SystemSleepFlag::WAIT_CLOUD)
            .duration(2min);
        System.sleep(config);
    }
}

bool checkForTamper() {
    bool isTamperDetectedNow = measureForTamper();
    if (isTamperDetectedNow) {
        if (PLATFORM_ID == PLATFORM_ARGON) {
            Particle.publish("activityReport", "tamperDetected", 60, PUBLIC);
        }

        if (!isTamperDetected()) {
            // We only want to send positive edge to feed. 
            coopertownTamperFeed.send(true); 
        }

        lastTamperTimeMillis = millis();
    }

    return isTamperDetectedNow;
}

bool checkForMotion() {

    bool isMotionDetectedNow = digitalRead(MOTION_SENSOR_INPUT_PIN) == LOW;
    if (isMotionDetectedNow) {
        if (PLATFORM_ID == PLATFORM_ARGON) {
            Particle.publish("activityReport", "motionDetected", 60, PUBLIC);
        }

        if (!isMotionDetected()) {
            // We only want to send positive edge to feed. 
            coopertownOccupiedFeed.send(true); 
        }

        lastMotionTimeMillis = millis();
    }

    return isMotionDetectedNow;
}

void resetTamper() {
    lastTamperTimeMillis = -1L;
    coopertownTamperFeed.send(false); 
    if (PLATFORM_ID == PLATFORM_ARGON) {
        Particle.publish("activityReport", "tamperReset", 60, PUBLIC);
    }
}

void resetMotion() {
    lastMotionTimeMillis = -1L;
    coopertownOccupiedFeed.send(false); 
    if (PLATFORM_ID == PLATFORM_ARGON) {
        Particle.publish("activityReport", "motionReset", 60, PUBLIC);
    }
}

bool isTamperDetected() {
    return lastTamperTimeMillis > 0;
}

bool isMotionDetected() {
    return lastMotionTimeMillis > 0;
}

int minutesSinceLastMotion() {
    return (int)((millis() - lastMotionTimeMillis)/60000L);
}

void checkBattery(bool force) {
    float shuntvoltage = powerMeter.getShuntVoltage_mV();
    float busvoltage = powerMeter.getBusVoltage_V();
    batteryVoltageLevel = busvoltage + (shuntvoltage / 1000);

    bool batteryNeedsChargingNow = false;
    if (batteryVoltageLevel <= BATTERY_CHARGE_THRESHOLD_VOLTS) {
        batteryNeedsChargingNow = true;
    }

    if (force || (batteryNeedsChargingNow != batteryNeedsCharging)) {
        batteryNeedsCharging = batteryNeedsChargingNow;

        coopertownRechargeFeed.send(batteryNeedsCharging ? "RECHARGE" : "GOOD"); 
    }
}

bool measureForTamper() {

    bool tampered = false;

    LIS3DHSample sample;
    if (tamperMeter.getSample(sample)) {
        int CALIBRATION_VALUE = 17000;
        int MOTION_THRESHOLD = 3000;

        int motionSum = abs(sample.x + sample.y + sample.z);
        int motionValue = motionSum - CALIBRATION_VALUE;
        tampered = motionValue > MOTION_THRESHOLD;

        //Serial.printlnf("tamperMeterRaw: Sum=%d, Value=%d", motionSum, motionValue);
        Serial.printlnf("tamperMeter: %s", tampered ? "motion" : "stationary" );
    } else {
        Serial.println("no sample");
    }

    return tampered;
}