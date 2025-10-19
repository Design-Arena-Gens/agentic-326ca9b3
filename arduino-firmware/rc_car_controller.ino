#include <SoftwareSerial.h>

const uint8_t HC05_RX_PIN = 10;
const uint8_t HC05_TX_PIN = 11;

const uint8_t STEERING_IN1_PIN = 2;
const uint8_t STEERING_IN2_PIN = 3;
const uint8_t PROPULSION_IN3_PIN = 4;
const uint8_t STEERING_EN1_PIN = 5;
const uint8_t PROPULSION_IN4_PIN = 6;
const uint8_t PROPULSION_EN3_PIN = 7;

const uint8_t LED_PIN = 13;

const uint8_t MOTOR_SPEED_FULL = 255;
const uint8_t MOTOR_SPEED_OFF = 0;

const uint8_t LED_BLINK_DURATION_MS = 50;
const uint16_t BOOT_BLINK_DELAY_MS = 500;
const uint8_t BOOT_BLINK_COUNT = 3;

SoftwareSerial bluetoothSerial(HC05_RX_PIN, HC05_TX_PIN);

void setup() {
  pinMode(STEERING_IN1_PIN, OUTPUT);
  pinMode(STEERING_IN2_PIN, OUTPUT);
  pinMode(PROPULSION_IN3_PIN, OUTPUT);
  pinMode(PROPULSION_IN4_PIN, OUTPUT);
  pinMode(STEERING_EN1_PIN, OUTPUT);
  pinMode(PROPULSION_EN3_PIN, OUTPUT);
  pinMode(LED_PIN, OUTPUT);
  
  stopAllMotors();
  
  bluetoothSerial.begin(9600);
  
  performBootDiagnostic();
}

void loop() {
  if (bluetoothSerial.available() > 0) {
    const char command = bluetoothSerial.read();
    processCommand(command);
  }
}

void performBootDiagnostic() {
  for (uint8_t i = 0; i < BOOT_BLINK_COUNT; i++) {
    digitalWrite(LED_PIN, HIGH);
    delay(BOOT_BLINK_DELAY_MS);
    digitalWrite(LED_PIN, LOW);
    delay(BOOT_BLINK_DELAY_MS);
  }
}

void processCommand(const char command) {
  switch (command) {
    case 'F':
      moveForward();
      acknowledgeCommand();
      break;
    case 'B':
      moveBackward();
      acknowledgeCommand();
      break;
    case 'L':
      turnLeft();
      acknowledgeCommand();
      break;
    case 'R':
      turnRight();
      acknowledgeCommand();
      break;
    case 'S':
      stopAllMotors();
      acknowledgeCommand();
      break;
    default:
      stopAllMotors();
      break;
  }
}

void moveForward() {
  digitalWrite(PROPULSION_IN3_PIN, HIGH);
  digitalWrite(PROPULSION_IN4_PIN, LOW);
  analogWrite(PROPULSION_EN3_PIN, MOTOR_SPEED_FULL);
}

void moveBackward() {
  digitalWrite(PROPULSION_IN3_PIN, LOW);
  digitalWrite(PROPULSION_IN4_PIN, HIGH);
  analogWrite(PROPULSION_EN3_PIN, MOTOR_SPEED_FULL);
}

void turnLeft() {
  digitalWrite(STEERING_IN1_PIN, HIGH);
  digitalWrite(STEERING_IN2_PIN, LOW);
  analogWrite(STEERING_EN1_PIN, MOTOR_SPEED_FULL);
}

void turnRight() {
  digitalWrite(STEERING_IN1_PIN, LOW);
  digitalWrite(STEERING_IN2_PIN, HIGH);
  analogWrite(STEERING_EN1_PIN, MOTOR_SPEED_FULL);
}

void stopAllMotors() {
  digitalWrite(PROPULSION_IN3_PIN, LOW);
  digitalWrite(PROPULSION_IN4_PIN, LOW);
  analogWrite(PROPULSION_EN3_PIN, MOTOR_SPEED_OFF);
  
  digitalWrite(STEERING_IN1_PIN, LOW);
  digitalWrite(STEERING_IN2_PIN, LOW);
  analogWrite(STEERING_EN1_PIN, MOTOR_SPEED_OFF);
}

void acknowledgeCommand() {
  digitalWrite(LED_PIN, HIGH);
  delay(LED_BLINK_DURATION_MS);
  digitalWrite(LED_PIN, LOW);
}
