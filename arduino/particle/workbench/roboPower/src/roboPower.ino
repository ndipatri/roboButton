//
// Using the https://www.sparkfun.com/products/14544 current meter.
//
#include <Adafruit_IO_Client.h>

#define AIO_KEY "aio_WOta68HBxFSeeDyF8ESoZM2IG9rK"       // Adafruit IO AIO Key
TCPClient client;                                        // TCP Client used by Adafruit IO library

const int analogInPin = A0;

int lastAveragePower = -1;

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

// we're measuring alternating current, this value reference the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter.
float refValueMilliVolts = 2500; 

// We have this notion of detecting when we are in a specific 'mode'.
// This mode is indicated by the presence of sequence of averge power
// measurements that have a small deviation in value.  
bool inMode = false;

// If great than -1, we are in a calibration interval,
// during which time we should measure the average deviation found
// between adjacent average power measurements.
// We will use this once outside of this interval to detect when
// we are in our target mode.
int calibrationCycleCount = -1;
const int CALIBRATION_TOTAL_CYCLES = 10;
int powerDeviationThreshold = -1;
// this will be used as a cyclic buffer
int windowIndex = 0;
int slidingPowerDeviationWindow[CALIBRATION_TOTAL_CYCLES];

// This is how close an average power deviation has to be to the 
// 'averagePowerDeviationForMode' for us to trigger the mode.
// e.g. 'it can be 20% higher deviation and still trigger the mode.
int POWER_DEVIATION_THRESHOLD_PERCENT = 20;

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
Adafruit_IO_Feed averagePowerFeed = aioClient.getFeed("averagePower3");
Adafruit_IO_Feed inModeFeed = aioClient.getFeed("inMode");
Adafruit_IO_Feed averageDeviationFeed = aioClient.getFeed("averageDeviation");
Adafruit_IO_Feed rawPowerFeed = aioClient.getFeed("rawPower");

void setup() {
    Particle.variable("averagePower", averagePowerForCloud);
    Particle.variable("inMode", inModeForCloud);
    Particle.variable("isCalibrating", isCalibratingForCloud);
    Particle.variable("deviationThreshold", String(powerDeviationThreshold));

    Particle.function("startCalibration", startCalibration);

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

        rawPowerFeed.send(String(highestRawPowerValue));
        powerSum += highestRawPowerValue;

        delay(SAMPLE_INTERVAL_MILLIS);
    }
    int averagePower = powerSum / NUMBER_OF_SAMPLES_FOR_AVERAGE;

    int currentDeviation = abs(lastAveragePower - averagePower);
    log("dev: " + String(currentDeviation));

    lastAveragePower = averagePower;

    // Calibrate/Detect Mode

    // Regardless of what state we're in, we always push current deviation value
    // onto sliding average window
    windowIndex = (windowIndex + 1) % CALIBRATION_TOTAL_CYCLES;
    slidingPowerDeviationWindow[windowIndex] = currentDeviation;

    int currentDeviationAverage = calculateCurrentDeviationAverage();
    log("devAvg: " + String(currentDeviationAverage));
    averageDeviationFeed.send(currentDeviationAverage); 

    if (calibrationCycleCount > -1) {
        // in calibration phase
        isCalibratingForCloud = "YES";
        if (calibrationCycleCount >= CALIBRATION_TOTAL_CYCLES) {
            // Done calibrating
            powerDeviationThreshold = ((100 + POWER_DEVIATION_THRESHOLD_PERCENT)/100.0 * currentDeviationAverage);
            log("setDevThresh: " + String(powerDeviationThreshold));

            // turn it off
            calibrationCycleCount = -1;
        } else {
            // continue in calibration phase
            calibrationCycleCount++;
        }
    }

    if (calibrationCycleCount == -1) {
        isCalibratingForCloud = "NO";
    }

    if (powerDeviationThreshold > -1) {
        // We should look to see if we are in mode 

        if (currentDeviation < powerDeviationThreshold) {
            // We can declare we are in mode.
            inMode = true;
        } else {
            inMode = false;
        }
    }

    // Report results
    averagePowerForCloud = String(averagePower);
    averagePowerFeed.send(averagePowerForCloud); 
    Particle.publish("averagePower",
                     averagePowerForCloud,
                     60,
                     PUBLIC);

    inModeForCloud = inMode ? "ON" : "OFF";
    inModeFeed.send(inModeForCloud); 
    Particle.publish("inMode",
                     inModeForCloud,
                     60,
                     PUBLIC);

    delay(SAMPLE_INTERVAL_MILLIS);
}

int startCalibration(String command) {

    // This will trigger a measurement interval
    calibrationCycleCount = 0;

    return 1;
}

int calculateCurrentDeviationAverage() {
    int deviationSum = 0;
    for (int i = 0; i < CALIBRATION_TOTAL_CYCLES; i++) {
        deviationSum += slidingPowerDeviationWindow[i];
    }

    return deviationSum/CALIBRATION_TOTAL_CYCLES;
}

void log(String logString) {
    Particle.publish("log",
                     logString,
                     60,
                     PUBLIC);
}