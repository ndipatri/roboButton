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
const int MODE_POWER_THRESHOLD = 1500;

// we're measuring alternating current, this value reference the 
// center point for power measurements.  This is in millivolts and it's
// measured at the vOut pin of the current meter.
float refValueMilliVolts = 2500; 

// If we are 'inMode', the average power is above the MODE_POWER_THRESHOLD
bool inMode = false;

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
Adafruit_IO_Feed averagePowerFeed = aioClient.getFeed("averagePower3");
Adafruit_IO_Feed inModeFeed = aioClient.getFeed("inMode");
Adafruit_IO_Feed rawPowerFeed = aioClient.getFeed("rawPower");

void setup() {
    Particle.variable("averagePower", averagePowerForCloud);
    Particle.variable("inMode", inModeForCloud);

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

    if (averagePower >  MODE_POWER_THRESHOLD) {
        inMode = true;
    } else {
        inMode = false;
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

void log(String logString) {
    Particle.publish("log",
                     logString,
                     60,
                     PUBLIC);
}