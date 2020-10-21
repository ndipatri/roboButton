//
// Using the https://www.sparkfun.com/products/14544 current meter.
//
#include <Adafruit_IO_Client.h>

// This can be retrieved from https://io.adafruit.com/ndipatri/profile
// (or if you aren't ndipatri, you can create an account for free)
#define AIO_KEY "XXX"       // Adafruit IO AIO Key

TCPClient client;                                        // TCP Client used by Adafruit IO library

const int CURRENT_METER_PIN = A0;
const int POWER_PIN = D7;
const int AUX_PIN = D0;

// We're measuring alternating current, this value references the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter under zero load.
//
// This is necessary to taking a proper power measurement 
float refValueMilliVolts = 2500;

// This is the average power currently 
// being consumed by the attached device over a period of time defined by
// by NUMBER_OF_SAMPLES_FOR_AVERAGE and SAMPLE_INTERVAL_MILLIS
//
// Originally, it was thought this could be used to distinguish how the device was 
// used (e.g. Fortnite on XBox vs. television via XBox), but this proved not to be
// always reliable (e.g. XBox doign work in background used lots of CPU when the UI
// was not being used.
//
// Now average power is just used to determine when the XBox or whatever is using ANY 
// power.. If not, we make sure the warning system is turned off.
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

// If we are 'on', the average power is above the ACTIVE_POWER_THRESHOLD
bool isConsumingPower = false;

// Indicates if active time limit has been exceeded
bool onTimeLimitExceeded = false;

// When current active state was started.  We track this so we can accumulate how much time
// is spent active.
int onIntervalStartTimeMillis;

// When warning was started for current activity
int warningStartTimeMillis = -1;

// Length of warning
int warningTimeInMinutes = 10;

// How often we record activity time to daily total
const int ACTIVE_TIME_RECORD_INTERVAL_MILLIS = 1000 * 60 * 5; // 5 minutes

// Keeps track of the last time we synchronized our wall clock with
// the server
int lastClockSyncMillis = 0;

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/averagepower6
Adafruit_IO_Feed averagePowerFeed = aioClient.getFeed("averagePower6");
// https://io.adafruit.com/ndipatri/feeds/onTimeInMinutes2
Adafruit_IO_Feed onTimeInMinutesFeed = aioClient.getFeed("onTimeInMinutes2");

void setup() {
    pinMode(POWER_PIN, OUTPUT);
    pinMode(AUX_PIN, OUTPUT);

    Particle.variable("averagePower", averagePower);
    Particle.variable("isConsumingPower", isConsumingPower);
    Particle.variable("roboPowerEnabled", getEnabled);
    Particle.variable("onTimeLimitMinutes", getOnTimeLimitMinutes);
    Particle.variable("warningTimeInMinutes", warningTimeInMinutes);
    Particle.variable("onTimeInMinutes", getTimeSpentOnMinutes);
    Particle.variable("activePowerThreshold", getActivePowerThreshold);
    Particle.variable("onTimeLimitExceeded", onTimeLimitExceeded);
    Particle.variable("warningStartTimeMillis", warningStartTimeMillis);
    Particle.variable("dailyAllowanceTotalInMinutes", getDailyAllowanceMinutes);
    
    Particle.function("enableRoboPowerWithTimeLimit", enableRoboPowerWithTimeLimit);
    Particle.function("disableRoboPowerAndTurnPowerOn", disableRoboPowerAndTurnPowerOn);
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

    // If false, we ALWAYS keep power on and don't emit warnings. This is a way to completely 
    // disable roboPower!
    if (!getEnabled()) {

        turnOffAux();
        turnOnPower();

        delay(1000);

        return;
    }

    // Spend time measuring power (~ 3 minutes)
    averagePower = calculateAveragePower();

    String averagePowerForCloud = String(averagePower);
    //averagePowerFeed.send(averagePowerForCloud); 

    int now = millis();

    // Track start of activity based on power consumption ...
    // (if power threshold has been defined)
    int activePowerThreshold = getActivePowerThreshold();
    if ((activePowerThreshold > -1) && 
        (averagePower > activePowerThreshold)) {
        if (!isConsumingPower) {
            // begining activity .. start to track time.
            onIntervalStartTimeMillis = now;
        }
        isConsumingPower = true;
    } else {
        isConsumingPower = false;
    }
    log("isConsumingPower", String(isConsumingPower));

    // update activity time consumed so far today ...
    if (isConsumingPower) {
        int lengthOfCurrentActivityMillis = now - onIntervalStartTimeMillis;
        if (lengthOfCurrentActivityMillis > ACTIVE_TIME_RECORD_INTERVAL_MILLIS) {
            addToOnTime(lengthOfCurrentActivityMillis/60000);

            // we've recorded this time, so restart counter
            onIntervalStartTimeMillis = now;
        }
    }
    int onTimeInMinutes = getTimeSpentOnMinutes();

    onTimeLimitExceeded = (onTimeInMinutes > getOnTimeLimitMinutes());

    if (getEnabled() && onTimeLimitExceeded) {
        log("onTime", "Time exceeded-" + String(onTimeInMinutes) + "- Turning off");

        stopWarning(); // just in case a warning is in progress
        turnOffPower();
    } else {
        log("onTime", String(onTimeInMinutes));
        turnOnPower();     
    }

    // manage warning
    if (isConsumingPower) {
        if (warningStartTimeMillis < 0) {
            // warning not started yet for this active period 

            if (getEnabled() && getTimeRemainingUntilWarningMinutes() <= 0) {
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

        // Update day
        setDailyAllowanceMinutes(0);
        changeDay(today);
    }

    // manage wall clock.. since this device runs constantly, its clock can
    // drift.
    log("timeCheck", "time is " + Time.timeStr());
    if (now - lastClockSyncMillis > 1000 * 60 * 60 * 24) {
        // Request time synchronization from the Particle Device Cloud
        Particle.syncTime();
        lastClockSyncMillis = now;
    }

    delay(1000);
}

int getTimeRemainingUntilWarningMinutes() {
    return getOnTimeLimitMinutes() - getTimeSpentOnMinutes() - warningTimeInMinutes;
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

int enableRoboPowerWithTimeLimit(String _newTimeLimitInMinutes) {

    log("reset", "onTime") ;
    
    // Calculate how much we are increasing daily allowance
    int increaseInAllowance = _newTimeLimitInMinutes.toInt();
    if (getEnabled()) {
        int howMuchTimeLeftWithCurrentLimit = (getOnTimeLimitMinutes() - getTimeSpentOnMinutes());

        // give credit for what has yet to be used
        increaseInAllowance -= howMuchTimeLeftWithCurrentLimit;
    }
    log("dailyAllowanceIncrease", "(" + String(increaseInAllowance) + ")");
    addToDailyAllowanceTime(increaseInAllowance);

    setEnabled(true);

    isConsumingPower = false;

    // Re-enable warnings
    warningStartTimeMillis = -1;

    setOnTimeLimitMinutes(_newTimeLimitInMinutes.toInt());
    setTimeSpentOnMinutes(0);
    turnOnPower();
    stopWarning();  

    // Some of these variables will be updated in the next loop but
    // we don't want to wait that long
    onTimeLimitExceeded = false;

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
    int timeSpentOnMinutes = getTimeSpentOnMinutes();

    timeSpentOnMinutes += lengthOfCurrentActivityMinutes;

    setTimeSpentOnMinutes(timeSpentOnMinutes);
}

void addToDailyAllowanceTime(int dailyAllowanceIncreaseMinutes) {
    int dailyAllowanceMinutes = getDailyAllowanceMinutes();

    dailyAllowanceMinutes += dailyAllowanceIncreaseMinutes;

    setDailyAllowanceMinutes(dailyAllowanceMinutes);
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

int disableRoboPowerAndTurnPowerOn(String _na) {

    // just in case.
    stopWarning();  
    turnOnPower();

    setEnabled(false);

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

struct Storage {
  int version;
  int day;
  int timeSpentOnMinutes;
  int activePowerThreshold;
  int dailyAllowanceMinutes;
  int onTimeLimitMinutes;
  bool enabled;
};

Storage getStorage() {
    Storage storage;
    EEPROM.get(0, storage);
    if (storage.version != 0) {
        // EEPROM was empty -> initialize myObj
        Storage defaultStorage = { 0, -1, 0, -1, 0, 75, false};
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

void changeDay(int _day) {
    Storage storage = getStorage();
    storage.day = _day;

    setStorage(storage);
}

int getTimeSpentOnMinutes() {
    return getStorage().timeSpentOnMinutes;
}

void setTimeSpentOnMinutes(int _timeSpentOnMinutes) {
    Storage storage = getStorage();
    storage.timeSpentOnMinutes = _timeSpentOnMinutes;
    setStorage(storage);
}

int getOnTimeLimitMinutes() {
    return getStorage().onTimeLimitMinutes;
}

void setOnTimeLimitMinutes(int _onTimeLimitMinutes) {
    Storage storage = getStorage();
    storage.onTimeLimitMinutes = _onTimeLimitMinutes;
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

void setDailyAllowanceMinutes(int _dailyAllowanceMinutes) {
    Storage storage = getStorage();
    storage.dailyAllowanceMinutes = _dailyAllowanceMinutes;
    setStorage(storage);
}

bool getEnabled() {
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