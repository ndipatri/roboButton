#include <Adafruit_IO_Client.h>

// This can be retrieved from https://io.adafruit.com/ndipatri/profile
// (or if you aren't ndipatri, you can create an account for free)
#define AIO_KEY "aio_jgZa107HU9UpMKse4GBNifStTFb0" // Adafruit IO AIO Key

TCPClient client; // TCP Client used by Adafruit IO library

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint.. 
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);

// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/coopertownOccupiedT1
Adafruit_IO_Feed coopertownOccupiedFeed = aioClient.getFeed("coopertownOccupiedT1");

// The sensor is configured NC (normally closed)
int MOTION_SENSOR_INPUT_PIN = D6; 

// We want to indicate when we are actively listening to sensor input
int MOTION_LISTENING_LED_OUTPUT_PIN = D7; 

long lastMotionTimeMillis = -1L;

long MOTION_POLL_DURATION_MINUTES = 1;

void setup() {

    Particle.variable("minutesSinceLastMotion", minutesSinceLastMotion);

    pinMode(MOTION_SENSOR_INPUT_PIN, INPUT_PULLUP);
    pinMode(MOTION_LISTENING_LED_OUTPUT_PIN, OUTPUT);
}

void loop() {

    // NJD TODO - comment these out to conserve data, eventually
    Particle.publish("activityReport", "awake", 60, PUBLIC);
    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, HIGH);

    long startTime = millis();
    bool isMotionDetected = false;

    // stay awake until we hear motion or we reach MOTION_POLL_DURATION_MINUTES
    bool isMotionDetectedNow = false;
    while(!isMotionDetectedNow && ((millis() - startTime) < (MOTION_POLL_DURATION_MINUTES*60000))) {

        isMotionDetectedNow = digitalRead(MOTION_SENSOR_INPUT_PIN) == LOW;

        if (isMotionDetectedNow) {
            Particle.publish("activityReport", "motionDetected", 60, PUBLIC);
            lastMotionTimeMillis = millis();
        }

        // when triggered, motion sensor only indicates for 3 seconds...
        delay(500);
    }

    if (isMotionDetected != isMotionDetectedNow) {
        coopertownOccupiedFeed.send(isMotionDetectedNow); 
    }
    isMotionDetected = isMotionDetectedNow;

    // NJD TODO - comment these out to conserve data, eventually
    Particle.publish("activityReport", "sleep", 60, PUBLIC);
    digitalWrite(MOTION_LISTENING_LED_OUTPUT_PIN, LOW);

    // see https://docs.particle.io/reference/device-os/firmware/boron/#sleep
    SystemSleepConfiguration config;
    config.mode(SystemSleepMode::STOP)
      .network(NETWORK_INTERFACE_CELLULAR)
      .flag(SystemSleepFlag::WAIT_CLOUD)
      .duration(2min);
    System.sleep(config);
}

int minutesSinceLastMotion() {
    return (int)((millis() - lastMotionTimeMillis)/60000L);
}