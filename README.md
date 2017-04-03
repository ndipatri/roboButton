This project is a ‘case study’ implementation of Bluetooth geo-fencing.  It’s open-source and freely available.
The project consists of Android and [Arduino](http://en.wikipedia.org/wiki/Arduino) code and some hardware readily available online.

(this document is under construction, but you can get the general idea)

At it's core, this Android application is a normal IoT application: a list of 'RoboButtons' that are online and ready to
be turned on and off.  These 'RoboButtons' (see schematics in 'media' folder) are powered by the Particle Photon, which is a
wifi-enabled Arduino-based microprocessor.  I've built various hardware versions of the RoboButton including a door lock,
a 'smart' extension cord, and even an air cannon! (see 3D Printer designs for various projects in '3dEnclosures' folder)

What makes this Application unique is that these RoboButtons can be associated with a nearby Bluetooth Beacon.  If so, the
button is only presented to the user when the beacon is nearby.

In this way, the beacons provide a 'proximal context' so the user only sees the buttons that are nearby.  If the application
is backgrounded, the user is presented with a notification as buttons become nearby or far.

This application is also my experimentation platform.  As such, it have NO testing of any kind - unit or instrumentation.
Such tests only hinder rapid prototying projects such as this but, as we all know, are essential for the real world :-)

Because monitoring for beacons consumes power and this application monitors for beacons even when backgrounded, I've
been experimenting with motion detection.  The idea is if the device in stationary, you don't need to monitor for beacons
as your 'proximal context' is not changing.

Another big thing I've done with this application is I've used RxJava and Realm to implement a functional reactive design
without using an Otto Bus.

Estimote Beacons can be purchased at : https://order.estimote.com/

RoboButton parts (indicated in the schematic diagrams) can be purchased from SparkFun Electronics: https://www.sparkfun.com/
and Adafruit (https://www.adafruit.com/)




