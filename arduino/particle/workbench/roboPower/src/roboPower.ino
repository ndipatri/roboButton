//
// Using the https://www.sparkfun.com/products/14544 current meter.
//
#include <Adafruit_IO_Client.h>

#define AIO_KEY "aio_WOta68HBxFSeeDyF8ESoZM2IG9rK"       // Adafruit IO AIO Key
TCPClient client;                                        // TCP Client used by Adafruit IO library

const int analogInPin = A0;

String averagePowerForCloud = "0";
String inModeForCloud = "OFF";
String isCalibratingForCloud = "NO";

// Number of measurements taken in order to find a 'sample' data point of 
// power
const int NUMBER_OF_MEASUREMENTS_PER_SAMPLE = 20;
// How long to wait in between measurements
const int MEASUREMENT_INTERVAL_MILLIS = 2;

// Number of samples we take before we declare a power average
const int NUMBER_OF_SAMPLES_FOR_AVERAGE = 10;
// How long to wait in between samples
const int SAMPLE_INTERVAL_MILLIS = 5000;

// This is imperically derived by tracking the 'averagePower' w.r.t. 
// behavior of the device plugged into RoboPower.
const int ACTIVE_POWER_THRESHOLD = 1500;

// we're measuring alternating current, this value reference the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter.
float refValueMilliVolts = 2500; 

// If we are 'active', the average power is above the ACTIVE_POWER_THRESHOLD
bool isActive = false;

// When current active stat was started.  We track this so we can accumulate how much time
// is spent active.
int activeStartTimeMillis;

// For cloud representation
int activeTimeInMinutes = 0;

// This can be set through cloud as well
int activeTimeLimitHours = 1; // default is 1 hour for now

const int ACTIVE_TIME_RECORD_INTERVAL_MILLIS = 1000 * 60 * 2; // 2 minutes

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
Adafruit_IO_Feed averagePowerFeed = aioClient.getFeed("averagePower4");
Adafruit_IO_Feed activeTimeInMinutesFeed = aioClient.getFeed("activeTimeInMinutes");

void setup() {
    Particle.variable("averagePower", averagePowerForCloud);
    Particle.variable("isActive", isActive);
    Particle.variable("activeTimeLimitHours", activeTimeLimitHours);
    Particle.variable("activeTimeInMinutes", activeTimeInMinutes);

    Particle.function("setActiveTimeLimitHours", updateActiveTimeLimitInHours);
    Particle.function("clearActiveTime", clearActiveTime);

    aioClient.begin();

    // initialize serial communications at 9600 bps:
    Serial.begin(9600);
}

void loop() {

    // Spend time measuring power 
    // We're measuring AC current so we are trying to catch the peaks
    int powerSum = 0;
    for (int sampleIndex = 0; sampleIndex < NUMBER_OF_SAMPLES_FOR_AVERAGE; sampleIndex++) {

        int highestRawPowerValue = 0;
        for (int measurementIndex = 0; measurementIndex < NUMBER_OF_MEASUREMENTS_PER_SAMPLE; measurementIndex++) {

            int rawPower = abs(refValueMilliVolts - analogRead(analogInPin));
            if (rawPower > highestRawPowerValue) {
                highestRawPowerValue = rawPower;
            }

            delay(MEASUREMENT_INTERVAL_MILLIS);
        }

        powerSum += highestRawPowerValue;

        delay(SAMPLE_INTERVAL_MILLIS);
    }
    int averagePower = powerSum / NUMBER_OF_SAMPLES_FOR_AVERAGE;

    // Update active metrics.
    if (averagePower > ACTIVE_POWER_THRESHOLD) {
        if (!isActive) {
            // begining activity .. start to track time.
            activeStartTimeMillis = millis();
        }

        isActive = true;
    } else {
        isActive = false;
    }
    recordActiveTimeIfNecessary();
    checkAndUpdateDay();

    // Report results
    activeTimeInMinutes = getTimeSpentActiveTodayMinutes();

    averagePowerForCloud = String(averagePower);
    averagePowerFeed.send(averagePowerForCloud); 
    log("averagePower", averagePowerForCloud);

    log("isActive", String(isActive));

    activeTimeInMinutesFeed.send(activeTimeInMinutes);
    log("activeTimeInMinutes", String(activeTimeInMinutes));

    delay(SAMPLE_INTERVAL_MILLIS);
}

void recordActiveTimeIfNecessary() {
    if (isActive) {
        int now = millis();

        int lengthOfCurrentActivityMillis = now - activeStartTimeMillis;
        if (lengthOfCurrentActivityMillis > ACTIVE_TIME_RECORD_INTERVAL_MILLIS) {
            addToActiveTime(lengthOfCurrentActivityMillis/60000);

            // we've recorded this time, so restart counter
            activeStartTimeMillis = now;
        }
    }
}

int updateActiveTimeLimitInHours(String _newTimeLimitInHours) {

    activeTimeLimitHours = _newTimeLimitInHours.toInt(); 

    return 1;
}

int clearActiveTime(String _na) {
    setTimeSpentActiveTodayMinutes(0);

    return 1;
}

void addToActiveTime(int lengthOfCurrentActivityMinutes) {
    int timeSpentActiveTodayMinutes = getTimeSpentActiveTodayMinutes();

    timeSpentActiveTodayMinutes += lengthOfCurrentActivityMinutes;

    setTimeSpentActiveTodayMinutes(timeSpentActiveTodayMinutes);
}

void checkAndUpdateDay() {
    int today = Time.day();

    int recordedDay = getDay();

    if (recordedDay != today) {
        // Changing days, so reset activity time.
        setTimeSpentActiveTodayMinutes(0);

        // Update day
        setDay(today);
    }
}

// Returns -1 if day not yet set.
int getDay() {
    uint8_t day;
    EEPROM.get(1, day);
    if(day == 0xFF) {
        // EEPROM was empty -> initialize value
        day = -1;
    }

    return (int)day;
}

void setDay(int day) {
    EEPROM.write(1, day);
}

int getTimeSpentActiveTodayMinutes() {
    uint8_t timeSpentActiveTodayMinutes;
    EEPROM.get(2, timeSpentActiveTodayMinutes);
    if(timeSpentActiveTodayMinutes == 0xFF) {
        // EEPROM was empty -> initialize value
        timeSpentActiveTodayMinutes = 0;
    }

    return (int)timeSpentActiveTodayMinutes;
}

void setTimeSpentActiveTodayMinutes(int timeSpentActiveTodayMinutes) {
    EEPROM.write(2, timeSpentActiveTodayMinutes);
}

void log(String label, String logString) {
    Particle.publish(label,
                     logString,
                     60,
                     PUBLIC);
}