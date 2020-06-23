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

// This is imperically derived by tracking the 'averagePower' w.r.t. 
// behavior of the device plugged into RoboPower.
//int activePowerThreshold = 1700; // Fortnite on Xbox One
int activePowerThreshold = 800; // fan near desk

// If we are 'active', the average power is above the ACTIVE_POWER_THRESHOLD
bool isActive = false;

bool activityWarning = false;

// What percent of activity limit do we set warning flag
const int ACTIVITY_WARNING_THRESHOLD_PERCENT = 90;

// Indicates if active time limit has been exceeded
bool activeTimeLimitExceeded = false;

// When current active state was started.  We track this so we can accumulate how much time
// is spent active.
int activeStartTimeMillis;

// For cloud representation
int activeTimeInMinutes = 0;

// At what point we decide enough time has been spent being active
int activeTimeLimitHours = 1; // default is 1 hour for now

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
    Particle.variable("activeTimeLimitHours", activeTimeLimitHours);
    Particle.variable("activeTimeInMinutes", activeTimeInMinutes);
    Particle.variable("activePowerThreshold", activePowerThreshold);
    Particle.variable("activeTimeLimitExceeded", activeTimeLimitExceeded);
    Particle.variable("activityWarning", activityWarning);

    Particle.function("setActiveTimeLimitHours", updateActiveTimeLimitInHours);
    Particle.function("setActivePowerThreshold", updateActivePowerThreshold);
    Particle.function("clearActiveTime", clearActiveTime);
    Particle.function("setPowerOnOrOff", setPowerOnOrOff);

    aioClient.begin();

    turnOnPower();
    publishHouseWarning(false);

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
    if (averagePower > activePowerThreshold) {
        if (!isActive) {
            // begining activity .. start to track time.
            activeStartTimeMillis = millis();
        }
        isActive = true;
    } else {
        isActive = false;
    }
    log("isActive", String(isActive));

    // update activity time consumed so far today ...
    if (isActive) {
        int now = millis();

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

    activeTimeLimitExceeded = ((activeTimeInMinutes/60.0) > activeTimeLimitHours);

    if (activeTimeLimitExceeded) {
        turnOffPower();     
    } else {
        turnOnPower();     
    }

    bool currentActivityWarning = !activeTimeLimitExceeded && 
                                  (activeTimeInMinutes > ((activeTimeLimitHours*60.0) * (ACTIVITY_WARNING_THRESHOLD_PERCENT/100.0)));
    if (currentActivityWarning != activityWarning) {
        publishHouseWarning(currentActivityWarning);
    }
    activityWarning = currentActivityWarning;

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


int updateActiveTimeLimitInHours(String _newTimeLimitInHours) {

    activeTimeLimitHours = _newTimeLimitInHours.toInt(); 

    return 1;
}

int updateActivePowerThreshold(String _newActivePowerThreshold) {

    activePowerThreshold = _newActivePowerThreshold.toInt(); 

    return 1;
}

int clearActiveTime(String _na) {
    setTimeSpentActiveTodayMinutes(0);
    activeTimeInMinutes = 0;
    turnOnPower();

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
        turnOnPower();
        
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

void publishHouseWarning(bool warningState) {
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