//
// Using the https://www.sparkfun.com/products/14544 current meter.
//
#include <Adafruit_IO_Client.h>

// This can be retrieved from https://io.adafruit.com/ndipatri/profile
#define AIO_KEY "aio_veFI12ZLFiXpgbvoZOBeHUw4dJRu" // Adafruit IO AIO Key

TCPClient client; // TCP Client used by Adafruit IO library

const int CURRENT_METER_PIN = A0;
const int POWER_PIN = D7;
const int AUX_PIN = D0;

// Last time we recorded current activity.  
// We accumulate activity in chunks so our data is preserved through 
// a reset
int onIntervalStartTimeMillis = -1;

// How often we record activity time to daily total
const int ACTIVE_TIME_RECORD_INTERVAL_MILLIS = 1000 * 60 * 3; // 3 minutes

// Length of warning when time is almost up.
int warningTimeInMinutes = 10;

// When warning was started for current activity
int warningStartTimeMillis = -1;

// Keeps track of the last time we synchronized our wall clock with
// the server
int lastClockSyncMillis = 0;

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/dailyUsageTotalInMinutes
Adafruit_IO_Feed dailyUsageTotalInMinutesFeed = aioClient.getFeed("dailyUsageTotalInMinutes");

void setup() {
    pinMode(POWER_PIN, OUTPUT);
    pinMode(AUX_PIN, OUTPUT);

    Particle.variable("currentMeasuredPower", getCurrentMeasuredPower);
    Particle.variable("isConsumingPower", isConsumingPower);
    Particle.variable("roboPowerEnabled", isEnabled);
    Particle.variable("dailyUsageInMinutes", getDailyUsageTotalInMinutes);
    Particle.variable("warningTimeInMinutes", warningTimeInMinutes);
    Particle.variable("activePowerThreshold", getActivePowerThreshold);
    Particle.variable("onTimeLimitExceeded", exceededAllowance);
    Particle.variable("warningStartTimeMillis", warningStartTimeMillis);
    Particle.variable("timeLeftInMinutes", timeLeftInMinutes);
    Particle.variable("dailyAllowanceInMinutes", getDailyAllowanceMinutes);
    
    Particle.function("addMinutesToDailyAllowance", addMinutesToDailyAllowance);
    Particle.function("setDailyAllowanceMinutes", setDailyAllowanceMinutes);
    Particle.function("disableRoboPowerAndTurnPowerOn", disableRoboPowerAndTurnPowerOn);
    Particle.function("resetDailyAllowanceAndUsage", resetDailyAllowanceAndUsage);
    Particle.function("setWarningTimeMinutes", updateWarningTimeLimitInMinutes);
    Particle.function("setActivePowerThreshold", setActivePowerThresholdString);
    Particle.function("setPowerOnOrOff", setPowerOnOrOff);
    Particle.function("setAuxOnOrOff", setAuxOnOrOff);

    aioClient.begin();

    turnOnPower();
    stopWarning();

    // NJD TODO - If this were to move elsewhere, we could support something more
    // dynamic.. but this is ok for now.
    // Set time zone to Eastern USA daylight saving time
    Time.zone(-4);

    // initialize serial communications at 9600 bps:
    Serial.begin(9600);
}

void loop() {

    // This is a way to completely disable roboPower!
    if (!isEnabled()) {

        turnOffAux();
        turnOnPower();

        delay(1000);

        return;
    }

    // Spend time measuring power (~ 3 minutes)
    // There are periods of sleep during this measurement so cloud
    // functions are possible. 
    int currentMeasuredPower = calculateAveragePower();
    setCurrentMeasuredPower(currentMeasuredPower);

    int now = millis();

    // update activity time consumed so far today ...
    if (isConsumingPower()) {
        log("isConsumingPower", String(true));

        if (onIntervalStartTimeMillis < 0) {

            // We've only just started consuming power for the
            // current activity interval
            onIntervalStartTimeMillis = now;

        } else {

            // we track actiivty in intervals so we don't wait until time has been exceeded
            // before we report this usage.  We can watch it grow... This also protects
            // us from a restart. If use restarts, we've already recorded most of their usage :-)
            int lengthOfCurrentActivityMillis = now - onIntervalStartTimeMillis;
            if (lengthOfCurrentActivityMillis > ACTIVE_TIME_RECORD_INTERVAL_MILLIS) {
                int lengthOfCurentActivityMinutes = lengthOfCurrentActivityMillis/60000;

                log("incrementingOnTime", String(lengthOfCurentActivityMinutes));
                addToOnTime(lengthOfCurentActivityMinutes);

                // we've recorded this time, so restart counter
                onIntervalStartTimeMillis = now;
            }
        }
    } else {
        log("isConsumingPower", String(false));
    }

    int dailyUsageTotalInMinutes = getDailyUsageTotalInMinutes();
    if (isEnabled() && exceededAllowance()) {
        log("onTime", "Time exceeded-" + String(dailyUsageTotalInMinutes) + "- Turning off");

        onIntervalStartTimeMillis = -1;

        stopWarning(); // just in case a warning is in progress
        turnOffPower();
    } else {
        log("onTime", String(dailyUsageTotalInMinutes));
        turnOnPower();     
    }

    // manage warning
    if (isConsumingPower) {
        if (warningStartTimeMillis < 0) {
            // warning not started yet for this active period 

            if (isEnabled() &&
               getDailyAllowanceMinutes() > 0 &&
               getTimeRemainingUntilWarningMinutes() <= 0) {
                // Time for warning! 
                startWarning();
            }
        }
    } else {
        stopWarning();
    }

    // check day
    int today = Time.day(); 
    int recordedDay = getDay();
    log("checkDay", "(" + String(recordedDay) + "-" + String(today) + ")");

    if (today != recordedDay) {

        delay(250);
        log("checkDay", "day change") ;

        dailyUsageTotalInMinutesFeed.send(getDailyUsageTotalInMinutes());

        resetDailyAllowanceAndUsage("");

        setDay(today);
    }

    // manage wall clock.. since this device runs constantly, its clock can
    // drift.
    log("timeCheck", "time is " + Time.timeStr());
    if (now - lastClockSyncMillis > 1000 * 60 * 60 * 24) { // once a day
        // Request time synchronization from the Particle Device Cloud
        Particle.syncTime();
        lastClockSyncMillis = now;
    }

    delay(1000);
}

bool exceededAllowance() {
    return getDailyUsageTotalInMinutes() >= getDailyAllowanceMinutes();
}

bool isConsumingPower() {

    // Track start of activity based on power consumption ...
    // (if power threshold has been defined)
    int activePowerThreshold = getActivePowerThreshold();
    if ((activePowerThreshold > -1) && 
        (getCurrentMeasuredPower() > activePowerThreshold)) {
        return true;
    } else {
        return false;
    }
}

int getTimeRemainingUntilWarningMinutes() {
    return getDailyAllowanceMinutes() - getDailyUsageTotalInMinutes() - warningTimeInMinutes;
}

void startWarning() {
    warningStartTimeMillis = millis(); 
    publishWarning(true);
    turnOnAux();
}

void stopWarning() {
    publishWarning(false);
    turnOffAux();
}

// We're measuring alternating current, this value references the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter under zero load.
//
// This is necessary to taking a proper power measurement 
float REF_VALUE_MILLIVOLTS = 2500;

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

int calculateAveragePower() {
    // We're measuring AC current so we are trying to catch the peaks
    int powerSum = 0;
    for (int sampleIndex = 0; sampleIndex < NUMBER_OF_SAMPLES_FOR_AVERAGE; sampleIndex++) {

        int highestRawPowerValue = 0;
        for (int measurementIndex = 0; measurementIndex < NUMBER_OF_MEASUREMENTS_PER_SAMPLE; measurementIndex++) {

            int rawPower = abs(REF_VALUE_MILLIVOLTS - analogRead(CURRENT_METER_PIN));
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

int disableRoboPowerAndTurnPowerOn(String _na) {

    resetDailyAllowanceAndUsage("");

    turnOnPower();
    setEnabled(false);
    stopWarning();  // just in case

    return 1;
}

int resetDailyAllowanceAndUsage(String _ignore) {
    setDailyAllowanceMinutes(String(0));
    setDailyUsageTotalInMinutes(0);

    return 1;
}

int addMinutesToDailyAllowance(String _dailyAllowanceIncrease) {

    log("dailyAllowanceIncrease", "(" + String(_dailyAllowanceIncrease) + ")");
    addToDailyAllowanceTime(_dailyAllowanceIncrease.toInt());

    // Re-enable warnings
    stopWarning();  
    warningStartTimeMillis = -1;

    setEnabled(true);
    turnOnPower();

    return 1;
}

int updateWarningTimeLimitInMinutes(String _warningTimeInMinutes) {

    warningTimeInMinutes = _warningTimeInMinutes.toInt(); 

    return 1;
}

int setActivePowerThresholdString(String _newActivePowerThreshold) {

    setActivePowerThreshold(_newActivePowerThreshold.toInt());

    return 1;
}

void addToOnTime(int lengthOfCurrentActivityMinutes) {
    int dailyUsageTotalInMinutes = getDailyUsageTotalInMinutes();

    dailyUsageTotalInMinutes += lengthOfCurrentActivityMinutes;

    setDailyUsageTotalInMinutes(dailyUsageTotalInMinutes);
}

void addToDailyAllowanceTime(int dailyAllowanceIncreaseMinutes) {
    int dailyAllowanceMinutes = getDailyAllowanceMinutes();

    setDailyAllowanceMinutes(String(dailyAllowanceMinutes + dailyAllowanceIncreaseMinutes));
}

int setPowerOnOrOff(String onOrOff) {
    if (onOrOff.equalsIgnoreCase("on")) {
        turnOnPower();
    } else {
        turnOffPower();
    }

    return 1;
}

int setAuxOnOrOff(String onOrOff) {
    if (onOrOff.equalsIgnoreCase("on")) {
        turnOnAux();
    } else {
        turnOffAux();
    }

    return 1;
}

void turnOnPower() {
    if (digitalRead(POWER_PIN) == LOW) {
        digitalWrite(POWER_PIN, HIGH);
    }
}

void turnOnAux() {
    if (digitalRead(AUX_PIN) == LOW) {
        digitalWrite(AUX_PIN, HIGH);
    }
}


void turnOffPower() {
    if (digitalRead(POWER_PIN) == HIGH) {
        digitalWrite(POWER_PIN, LOW);
    }
}

void turnOffAux() {
    if (digitalRead(AUX_PIN) == HIGH) {
        digitalWrite(AUX_PIN, LOW);
    }
}

int timeLeftInMinutes() {
    return getDailyAllowanceMinutes() - getDailyUsageTotalInMinutes();
} 

struct Storage {
  int version;
  int day;
  int activePowerThreshold;
  int dailyAllowanceMinutes;
  int dailyUsageTotalInMinutes;


// This is the average power currently 
// being consumed by the attached device over a period of time defined by
// by NUMBER_OF_SAMPLES_FOR_AVERAGE and SAMPLE_INTERVAL_MILLIS
  int currentMeasuredPower;


  bool enabled;
};

Storage getStorage() {
    Storage storage;
    EEPROM.get(0, storage);

    // Only if you change this version will this firmware be cleared out,
    // even when flash new code to the particle device.
    if (storage.version != 6) {
        // EEPROM was empty -> initialize myObj
        Storage defaultStorage = { 6, -1, 1000, 0, 0, 0, true};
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

int getDailyUsageTotalInMinutes() {
    return getStorage().dailyUsageTotalInMinutes;
}

void setDailyUsageTotalInMinutes(int _dailyUsageTotalInMinutes) {
    Storage storage = getStorage();
    storage.dailyUsageTotalInMinutes = _dailyUsageTotalInMinutes;
    setStorage(storage);
}

int getCurrentMeasuredPower() {
    return getStorage().currentMeasuredPower;
}

void setCurrentMeasuredPower(int _currentMeasuredPower) {
    Storage storage = getStorage();
    storage.currentMeasuredPower = _currentMeasuredPower;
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

int getDailyAllowanceMinutes() {
    return getStorage().dailyAllowanceMinutes;
}

int setDailyAllowanceMinutes(String _dailyAllowanceMinutes) {

    Storage storage = getStorage();
    storage.dailyAllowanceMinutes = _dailyAllowanceMinutes.toInt();
    setStorage(storage);

    return 1;
}

bool isEnabled() {
    return getStorage().enabled;
}

void setEnabled(bool _enabled) {
    Storage storage = getStorage();
    storage.enabled = _enabled;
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