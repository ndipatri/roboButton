This project is a ‘case study’ implementation of Bluetooth geo-fencing.  It’s open-source and freely available.  The project consists of Android and [Arduino](http://en.wikipedia.org/wiki/Arduino) code and some hardware readily available online.

(this document is under construction, but you can get the general idea)

Here's a [quick video](https://www.youtube.com/watch?v=K9NtrOZGosg) that demonstrates this project 

It's a work-in-progress - meant to be used purely for inspiration and experimentation.  At present, it's a simple demonstration:  An Android phone running the RoboButton application in the background will consume very little power as it monitors for nearby beacons, provided by Estimote.
Once the phone detects a beacon, it then scans for any nearby 'buttons'.   If a button is found, the application then initiates a low-power BLE connection.

While connected, the application presents the user with a simple UI button.  Toggling this button on the phone will toggle the state of the relay on the remote button using the BLE connection.  This relay can handle line-current; so you can power on and off an electric lamp, as an example.

The application includes an 'auto' mode:  when a button is found, it is immediately turned on.  When a beacon is 'lost', it immediately turns off the button.  This auto-mode works because the beaconRange of the RoboButton is much greater than the configured beaconRange of the beacon.  The application considers itself 'out of beaconRange' of the beacon well before actual communications with the beacon is lost.

This application also uses notifications in conjunction with a background service to provide the user with the ability to control the button completely from the Android Notification Bar --> without explicitly launching the application.

This app can support multiple, simultaneous beacons and buttons.

Keep in mind, however, that since RoboButtons uses BLE, they only support a single concurrent connection: you can't have two people simultaneously talking to the same RoboButton.

I've included schematic diagrams and OpenScad 3D drawings so you can build your own RoboButtons!

Estimote Beacons can be purchased at : https://order.estimote.com/

RoboButton parts (indicated in the schematic diagrams) can be purchased from SparkFun Electronics: https://www.sparkfun.com/

The heart of the RoboButton is the LightBlue 'Bean'.  It's a micro-Arduino platform with a built-in BLE radio.  This can be purchased
from Punchthrough Designs (or from Amazon):  http://store.punchthrough.com/collections/all/products/bean


Latest additions:

1. Google Proximity API.  I use this to provide 'labels' to both the nearby beacon and any connected buttons.  These labels will be seen by anyone using RoboButton to control these devices.
2. Awareness API.  I use this currently only to detect when the user in 'on foot'.  I only scan for beacons during this time in order to save power.




