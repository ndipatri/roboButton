//
// Using the https://www.sparkfun.com/products/14544 current meter.
//
#include <Adafruit_IO_Client.h>

#define AIO_KEY "aio_KozU08HySJm5EoyLhCOTIJS5bU2j"       // Adafruit IO AIO Key
TCPClient client;                                        // TCP Client used by Adafruit IO library

const int CURRENT_METER_PIN = A0;
const int POWER_PIN = D7;

// We're measuring alternating current, this value references the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter under zero load.
//
// This is necessary to taking a proper power measurement 
float refValueMilliVolts = 2500;

// This is the most important thing :-)  This is the average power currently 
// being consumed by the attached device over a period of time defined by
// by NUMBER_OF_SAMPLES_FOR_AVERAGE and SAMPLE_INTERVAL_MILLIS
int averagePower = 0;

// We use a number of 'measurements' taken over a short period of time (milliseconds) to render sample.
// We then average those samples over a much larger period of time (seconds)

// Number of measurements taken in order to find a 'sample' data point of 
// power
const int NUMBER_OF_MEASUREMENTS_PER_SAMPLE = 20;
// How long to wait in between measurements
const int MEASUREMENT_INTERVAL_MILLIS = 2;

// Number of samples we take before we declare a power average
const int NUMBER_OF_SAMPLES_FOR_AVERAGE = 40;
// How long to wait in between samples
const int SAMPLE_INTERVAL_MILLIS = 5000;

// If we are 'active', the average power is above the ACTIVE_POWER_THRESHOLD
bool isActive = false;

// Indicates if active time limit has been exceeded
bool activeTimeLimitExceeded = false;

// When current active state was started.  We track this so we can accumulate how much time
// is spent active.
int activeStartTimeMillis;

// When warning was started for current activity
int warningStartTimeMillis = -1;

// Will be true if warningStartTimeMillis is > -1
boolean warningForCloud = false;

// indicates warning has been issued and finished for current activity
bool warningFinished = false;

// Length of warning
int warningTimeInMinutes = 5;

// For cloud representation
int activeTimeInMinutes = 0;

// Only reflects what's stored in EEPROM.  Will be overwritten every void loop
// with stored value.
int activePowerThresholdForCloud = -1;

// At what point we decide enough time has been spent being active
int activeTimeLimitMinutes = 60; // default is 1 hour for now

// How often we record activity time to daily total
const int ACTIVE_TIME_RECORD_INTERVAL_MILLIS = 1000 * 60 * 5; // 5 minutes

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
Adafruit_IO_Feed averagePowerFeed = aioClient.getFeed("averagePower5");
Adafruit_IO_Feed activeTimeInMinutesFeed = aioClient.getFeed("activeTimeInMinutes");

void setup() {
    pinMode(POWER_PIN, OUTPUT);

    Particle.variable("averagePower", averagePower);
    Particle.variable("isActive", isActive);
    Particle.variable("activeTimeLimitMinutes", activeTimeLimitMinutes);
    Particle.variable("warningTimeInMinutes", warningTimeInMinutes);
    Particle.variable("activeTimeInMinutes", activeTimeInMinutes);
    Particle.variable("activePowerThreshold", activePowerThresholdForCloud);
    Particle.variable("activeTimeLimitExceeded", activeTimeLimitExceeded);
    Particle.variable("activityWarningIssued", warningForCloud);

    Particle.function("setActiveTimeLimitMinutes", updateActiveTimeLimitInMinutes);
    Particle.function("setWarningTimeMinutes", updateWarningTimeLimitInMinutes);
    Particle.function("setActivePowerThreshold", updateActivePowerThreshold);
    Particle.function("clearActiveTime", clearActiveTime);
    Particle.function("setPowerOnOrOff", setPowerOnOrOff);

    aioClient.begin();

    turnOnPower();
    publishWarning(false);

    // initialize serial communications at 9600 bps:
    Serial.begin(9600);
}

void loop() {

    // Spend time measuring power (~ 3 minutes)
    averagePower = calculateAveragePower();

    String averagePowerForCloud = String(averagePower);
    averagePowerFeed.send(averagePowerForCloud); 
    log("averagePower", averagePowerForCloud);


    // Track start of activity based on power consumption ...
    // (if power threshold has been defined)
    activePowerThresholdForCloud = getActivePowerThreshold();
    if ((activePowerThresholdForCloud > -1) && 
        (averagePower > activePowerThresholdForCloud)) {
        if (!isActive) {
            // begining activity .. start to track time.
            activeStartTimeMillis = millis();
        }
        isActive = true;
    } else {
        isActive = false;
    }
    log("isActive", String(isActive));

    int now = millis();
    // update activity time consumed so far today ...
    if (isActive) {

        int lengthOfCurrentActivityMillis = now - activeStartTimeMillis;
        if (lengthOfCurrentActivityMillis > ACTIVE_TIME_RECORD_INTERVAL_MILLIS) {
            addToActiveTime(lengthOfCurrentActivityMillis/60000);

            // we've recorded this time, so restart counter
            activeStartTimeMillis = now;
        }
    }

    activeTimeInMinutes = getTimeSpentActiveTodayMinutes();
    activeTimeInMinutesFeed.send(activeTimeInMinutes);
    log("activeTimeInMinutes", String(activeTimeInMinutes));

    activeTimeLimitExceeded = (activeTimeInMinutes > activeTimeLimitMinutes);

    if (activeTimeLimitExceeded) {
        if (isActive) {
            turnOffPower();
        } else {
            // Even if limit is exceeded, allow low power operation that is
            // not considered 'active'
            turnOnPower();
        }
    } else {
        turnOnPower();     
    }

    // manage warning
    if (isActive) {

        if (warningStartTimeMillis < 0) {
            // warning not started yet for this active period 
            warningForCloud = "false";

            int whenWarningShouldStartMillis = activeStartTimeMillis + activeTimeLimitMinutes*60000 - warningTimeInMinutes*60000;
            if (now > whenWarningShouldStartMillis) {
                // Time for warning! 
                publishWarning(true);
                warningStartTimeMillis = now; 
            }
        } else {
            // warning started for this active period
            warningForCloud = "true";

            if (!warningFinished &&
                ((now - warningStartTimeMillis) > warningTimeInMinutes*60000)) {

                // Warning is expired has hasn't been finished yet.
                publishWarning(false);
                warningFinished = true;
            }
        }
    }

    checkAndUpdateDay();
}

int calculateAveragePower() {
    // We're measuring AC current so we are trying to catch the peaks
    int powerSum = 0;
    for (int sampleIndex = 0; sampleIndex < NUMBER_OF_SAMPLES_FOR_AVERAGE; sampleIndex++) {

        int highestRawPowerValue = 0;
        for (int measurementIndex = 0; measurementIndex < NUMBER_OF_MEASUREMENTS_PER_SAMPLE; measurementIndex++) {

            int rawPower = abs(refValueMilliVolts - analogRead(CURRENT_METER_PIN));
            if (rawPower > highestRawPowerValue) {
                highestRawPowerValue = rawPower;
            }

            delay(MEASUREMENT_INTERVAL_MILLIS);
        }

        powerSum += highestRawPowerValue;

        delay(SAMPLE_INTERVAL_MILLIS);
    }

    return powerSum / NUMBER_OF_SAMPLES_FOR_AVERAGE;
}


int updateActiveTimeLimitInMinutes(String _newTimeLimitInMinutes) {

    activeTimeLimitMinutes = _newTimeLimitInMinutes.toInt(); 

    return 1;
}

int updateWarningTimeLimitInMinutes(String _warningTimeInMinutes) {

    warningTimeInMinutes = _warningTimeInMinutes.toInt(); 

    return 1;
}

int updateActivePowerThreshold(String _newActivePowerThreshold) {

    if (averagePower > 0) {
        int threshold = (int)(averagePower * .85);

        setActivePowerThreshold(threshold);

        activePowerThresholdForCloud = getActivePowerThreshold();
    }

    return 1;
}

int clearActiveTime(String _na) {
    setTimeSpentActiveTodayMinutes(0);
    activeTimeInMinutes = 0;
    warningStartTimeMillis = -1;
    warningFinished = false;
    publishWarning(false);
    turnOnPower();
    warningForCloud = "false";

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

        log("checkAndUpdateDay", "day change!");
        // Changing days, so reset activity time.
        clearActiveTime("");
        
        // Update day
        setDay(today);
    }
}

int setPowerOnOrOff(String onOrOff) {
    if (onOrOff.equalsIgnoreCase("on")) {
        turnOnPower();
    } else {
        turnOffPower();
    }

    return 1;
}

void turnOnPower() {
    digitalWrite(POWER_PIN, HIGH);
}

void turnOffPower() {
    digitalWrite(POWER_PIN, LOW);
}

struct Storage {
  int version;
  int day;
  int timeSpentActiveTodayMinutes;
  int activePowerThreshold;
};

Storage getStorage() {
    Storage storage;
    EEPROM.get(0, storage);
    if (storage.version != 0) {
        // EEPROM was empty -> initialize myObj
        Storage defaultStorage = { 0, -1, 0, -1 };
        storage = defaultStorage;
    }
    
    return storage;
}

void setStorage(Storage storage) {
    EEPROM.put(0, storage);
}

// Returns -1 if  not yet set.
int getDay() {
    return getStorage().day;
}

void setDay(int _day) {
    Storage storage = getStorage();
    storage.day = _day;
    setStorage(storage);
}

int getTimeSpentActiveTodayMinutes() {
    return getStorage().timeSpentActiveTodayMinutes;
}

void setTimeSpentActiveTodayMinutes(int _timeSpentActiveTodayMinutes) {
    Storage storage = getStorage();
    storage.timeSpentActiveTodayMinutes = _timeSpentActiveTodayMinutes;
    setStorage(storage);
}

// This is imperically derived by tracking the 'averagePower' w.r.t. 
// behavior of the device plugged into RoboPower.
// 1700; // Fortnite on Xbox One
// 800; // fan near desk
// Returns -1 if day not yet set.
int getActivePowerThreshold() {
    return getStorage().activePowerThreshold;
}

void setActivePowerThreshold(int _activePowerThreshold) {
    Storage storage = getStorage();
    storage.activePowerThreshold = _activePowerThreshold;
    setStorage(storage);
}

void publishWarning(bool warningState) {
    if (warningState) {
        Particle.publish("houseWarningOn", "", 60, PUBLIC);
    } else {
        Particle.publish("houseWarningOff", "", 60, PUBLIC);
    }
}

void log(String label, String logString) {
    Particle.publish(label,
                     logString,
                     60,
                     PUBLIC);
}