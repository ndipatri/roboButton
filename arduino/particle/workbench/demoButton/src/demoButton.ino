#include <Adafruit_IO_Client.h>

// This can be retrieved from https://io.adafruit.com/ndipatri/profile
// (or if you aren't ndipatri, you can create an account for free)
#define AIO_KEY "aio_KeSa40sVI38VeHOIqRgZDyKX1bTN"  // Adafruit IO AIO Key

TCPClient client; // TCP Client used by Adafruit IO library

// Create the AIO client object.. This knows how to push data to the
// Adafruit IO remote endpoint
Adafruit_IO_Client aioClient = Adafruit_IO_Client(client, AIO_KEY);
 
// These will automatically generate new feeds on the account defined by AIO_KEY
// https://io.adafruit.com/ndipatri/feeds/averagepower6
Adafruit_IO_Feed buttonTriggeredFeed = aioClient.getFeed("buttonTriggered");

int BUTTON = D7; 

void setup() {

    pinMode(BUTTON, OUTPUT);

    // Remote Particle Cloud clients can make functions calls against this device
    // while it is connected.
    Particle.function("triggerButton", triggerButtonFromCloud);
}

void loop() {
    delay(50); // save some trees
}

int triggerButtonFromCloud(String _ignore) {

    buttonTriggeredFeed.send(1);
    pulseSolenoidFourTimes();
    buttonTriggeredFeed.send(0);

    return 1;
}

void pulseSolenoidFourTimes() {
    for (int count=0; count<4; count++) {
        digitalWrite(BUTTON, HIGH);
        delay(500);
        digitalWrite(BUTTON, LOW);
        delay(500);
    }
}