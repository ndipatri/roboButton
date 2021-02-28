Servo pictureServo;
Servo cameraServo;

// Output PINS
int LIGHT_PIN = D7;
int PICTURE_SERVO_PIN = D0;
int CAMERA_SERVO_PIN = D1;

int cameraAnimateInts[] = {60, 80, 100, 120, 150, 120, 100, 80, 60, 80, 100, 120, 150, 120};
//int cameraAnimateInts[] = {140, 120, 100, 100, 100, 100, 80, 90, 100, 120, 140, 100, 90, 100, 120, 140, 100, 90};

void setup() {
    Serial.begin(9600);

    Particle.function("show", show);
    Particle.function("light", light);

    pinMode(LIGHT_PIN, OUTPUT); 
}

void loop() {
    delay(50); // save some trees
}

void rotateToPet() {
    pictureServo.write(0);
}
void rotateToVehicle() {
    pictureServo.write(80);  
}
void rotateToPerson() {
    pictureServo.write(180);  
}

int light(String command) {
    switchLight(command);

    return 1;
}

void switchLight(String command) {
    if (command.equals("on")) {
        digitalWrite(LIGHT_PIN, HIGH);  
    } else {
        digitalWrite(LIGHT_PIN, LOW);  
    }
}

int show(String type) {

    pictureServo.attach(PICTURE_SERVO_PIN);  
    cameraServo.attach(CAMERA_SERVO_PIN);  

    if (type.equals("pet")) {
        rotateToPet();
    }
    if (type.equals("vehicle")) {
        rotateToVehicle();
    }

    if (type.equals("person")) {
        rotateToPerson();
    }

    delay(500);

    switchLight("on");

    delay(3000);

    for (int index = 0; index < 11; index = index + 1) {
        cameraServo.write(cameraAnimateInts[index]);
        delay(1000); 
    }

    delay(500);

    switchLight("off");

    pictureServo.detach();  
    cameraServo.detach(); 

    return 1;
}

void publishParticleLog(String log) {
    Particle.publish("rfCage",
                      log,
                      60,
                      PUBLIC);

    INFO(log);
}