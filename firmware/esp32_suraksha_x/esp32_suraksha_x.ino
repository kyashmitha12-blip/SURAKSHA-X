/*
  SURAKSHA-X - Classic ESP32 worker-safety sensor prototype

  Hardware (ESP32 DevKit V1 / DOIT ESP32 DEVKIT V1, not ESP32-S3):
    DHT22 data      GPIO 4
    Active buzzer   GPIO 25
    I2C SDA         GPIO 21
    I2C SCL         GPIO 22
    SSD1306 OLED    128x64 at 0x3C
    MPU-6500/6050   I2C at 0x68

  Telemetry:
    - Newline-terminated JSON over USB serial at 115200 baud, always enabled.
    - Optional Wi-Fi telemetry when ENABLE_WIFI_MODE is 1.
      Local mode (BACKEND_USE_HTTPS=0) POSTs plain HTTP to the PC LAN backend.
      Cloud mode (BACKEND_USE_HTTPS=1) POSTs HTTPS to the public hostname,
      validates the Let's Encrypt certificate chain, and sends DEVICE_TOKEN.
      Set BACKEND_HOST/PORT and DEVICE_TOKEN in secrets.h (never localhost).
      Keep local plain-HTTP mode on a trusted network; do not port-forward it.

  Commands:
    USB serial (line based, newline terminated): MUTE, UNMUTE
    Wi-Fi: the ESP32 polls /api/v1/device/commands and acknowledges each command.
    Test commands: E/F/C buzzer patterns, T rotation demo, X stop test, R clear alert.
    Muting only silences the buzzer; sensing and fall detection keep running.
    The buzzer mute re-arms automatically when the current alert clears.

  The DHT22 measures surrounding air, not body temperature. Thresholds and fall
  detection are prototype values, not certified occupational-safety limits.
*/

#include <Wire.h>
#include <DHT.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <ArduinoJson.h>
#include <math.h>

#include "config.h"

#if ENABLE_WIFI_MODE
#include <WiFi.h>
#include <HTTPClient.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>
#include <freertos/task.h>
#if BACKEND_USE_HTTPS
#include <WiFiClientSecure.h>
#include <time.h>
#include "cloud_root_ca.h"
#endif
#endif

// ---------------- PIN AND DEVICE CONFIGURATION ----------------
#define OLED_RESET -1

// ---------------- ENVIRONMENT WARNING THRESHOLDS ----------------
// Prototype values with hysteresis; not certified workplace-safety limits.
const float TEMP_WARNING_C = 35.0f;
const float TEMP_CLEAR_C = 34.0f;
const float HUMIDITY_WARNING_PCT = 80.0f;
const float HUMIDITY_CLEAR_PCT = 77.0f;
const uint8_t WARNING_CONFIRM_READINGS = 2;
const uint8_t CLEAR_CONFIRM_READINGS = 3;

// ---------------- MPU-6500 DIRECT REGISTER DRIVER ----------------
const uint8_t MPU_ADDR = 0x68;
const uint8_t REG_CONFIG = 0x1A;
const uint8_t REG_GYRO_CONFIG = 0x1B;
const uint8_t REG_ACCEL_CONFIG = 0x1C;
const uint8_t REG_ACCEL_XOUT_H = 0x3B;
const uint8_t REG_PWR_MGMT_1 = 0x6B;
const uint8_t REG_WHO_AM_I = 0x75;
const uint8_t MPU_ID_6500 = 0x70;
const uint8_t MPU_ID_6050 = 0x68;

const float ACCEL_LSB_PER_G = 16384.0f;
const float GYRO_LSB_PER_DPS = 131.0f;
const float GRAVITY_MS2 = 9.80665f;
const float TEMP_6500_SCALE = 333.87f;
const float TEMP_6500_OFFSET = 21.0f;
const float TEMP_6050_SCALE = 340.0f;
const float TEMP_6050_OFFSET = 36.53f;

// ---------------- SAMPLING AND FALL-TUNING PARAMETERS ----------------
const uint32_t DHT_INTERVAL_MS = 2000;
// 100 Hz sampling keeps brief impact peaks inside the fall detector's view.
const uint32_t MPU_INTERVAL_MS = 10;
const uint32_t DISPLAY_INTERVAL_MS = 1000;

const float IMPACT_THRESHOLD_G = 2.5f;
const float ORIENTATION_CHANGE_DEG = 45.0f;
const float POSTURE_MIN_G = 0.65f;
const float POSTURE_MAX_G = 1.35f;
const float INACTIVITY_GYRO_RAD_S = 0.35f;
const uint32_t ORIENTATION_DEADLINE_MS = 3000;
const uint32_t INACTIVITY_CONFIRM_MS = 1500;
const uint32_t FALL_SEQUENCE_TIMEOUT_MS = 10000;
const uint32_t ROTATION_TEST_TIMEOUT_MS = 30000;

// ---------------- SENSOR OBJECTS ----------------
DHT dht(DHT_PIN, DHT_TYPE);
Adafruit_SSD1306 display(OLED_WIDTH, OLED_HEIGHT, &Wire, OLED_RESET);

struct MpuReading {
  float ax, ay, az;   // m/s^2
  float gx, gy, gz;   // rad/s
  float tempC;        // MPU internal temperature, not body temperature
};

MpuReading mpuReading = {0, 0, 0, 0, 0, 0, 0};

// ---------------- CURRENT SENSOR AND ALERT STATE ----------------
bool oledOK = false;
bool mpuOK = false;
bool mpuIs6050 = false;
bool dhtReadingValid = false;
bool tempWarning = false;
bool humidityWarning = false;
bool fallAlertLatched = false;
bool rotationTestArmed = false;
bool rotationTestAlert = false;
bool rotationTestStillTimerRunning = false;
const char *mpuName = "MPU";

float ambientTempC = NAN;
float relativeHumidity = NAN;
uint8_t tempHighCount = 0;
uint8_t tempClearCount = 0;
uint8_t humidityHighCount = 0;
uint8_t humidityClearCount = 0;

uint32_t lastDhtMs = 0;
uint32_t lastMpuMs = 0;
uint32_t lastDisplayMs = 0;
uint32_t lastTelemetryMs = 0;
uint32_t lastSerialReportMs = 0;

// Buzzer mute is intentionally separate from alert state: it silences output
// without stopping sensing or fall detection, and re-arms when alerts clear.
// volatile: written by the Wi-Fi task, read by the sensing loop.
volatile bool buzzerMuted = false;

// Incident identity for the latched fall. The backend uses this to send one
// SMS per incident only. A new incident ID is generated after a clear/re-latch.
String fallIncidentId = "";
uint32_t envSampleId = 0;

enum FallStage {
  FALL_MONITORING,
  FALL_WAIT_ORIENTATION,
  FALL_WAIT_INACTIVITY
};

FallStage fallStage = FALL_MONITORING;
uint32_t fallSequenceStartMs = 0;
uint32_t orientationDetectedMs = 0;
uint32_t inactivityStartMs = 0;
bool inactivityTimerRunning = false;
bool orientationBaselineReady = false;
float baselineAx = 0.0f;
float baselineAy = 0.0f;
float baselineAz = 0.0f;
float impactBaselineAx = 0.0f;
float impactBaselineAy = 0.0f;
float impactBaselineAz = 0.0f;
float accelerationMagnitude = 0.0f;
float gyroMagnitude = 0.0f;

enum BuzzerTestMode {
  BUZZER_TEST_NONE,
  BUZZER_TEST_ENVIRONMENT,
  BUZZER_TEST_FALL,
  BUZZER_TEST_COMBINED
};

BuzzerTestMode buzzerTestMode = BUZZER_TEST_NONE;
uint32_t buzzerTestUntilMs = 0;
uint32_t rotationTestUntilMs = 0;
uint32_t rotationTestStillStartMs = 0;
float rotationTestBaselineAx = 0.0f;
float rotationTestBaselineAy = 0.0f;
float rotationTestBaselineAz = 0.0f;

// ---------------- LOW-LEVEL I2C HELPERS ----------------
bool i2cReadBytes(uint8_t addr, uint8_t reg, uint8_t *out, uint8_t len) {
  Wire.beginTransmission(addr);
  Wire.write(reg);
  if (Wire.endTransmission(false) != 0) {
    return false;
  }

  if (Wire.requestFrom((int)addr, (int)len) != len) {
    return false;
  }

  for (uint8_t i = 0; i < len; ++i) {
    out[i] = (uint8_t)Wire.read();
  }
  return true;
}

bool i2cWriteByte(uint8_t addr, uint8_t reg, uint8_t value) {
  Wire.beginTransmission(addr);
  Wire.write(reg);
  Wire.write(value);
  return Wire.endTransmission() == 0;
}

// ---------------- MPU INITIALIZATION ----------------
bool initMPU() {
  Serial.print("MPU: probing 0x68... ");
  Wire.beginTransmission(MPU_ADDR);
  if (Wire.endTransmission() != 0) {
    Serial.println("FAILED");
    Serial.println("Check MPU power, ground, SDA=21, SCL=22 and address 0x68.");
    return false;
  }
  Serial.println("ACK");

  uint8_t id = 0;
  bool idOK = false;
  for (uint8_t tries = 0; tries < 5 && !idOK; ++tries) {
    idOK = i2cReadBytes(MPU_ADDR, REG_WHO_AM_I, &id, 1);
    if (!idOK) {
      delay(20);
    }
  }
  if (!idOK) {
    Serial.println("MPU ERROR: WHO_AM_I read failed.");
    return false;
  }

  Serial.print("MPU: WHO_AM_I = 0x");
  Serial.println(id, HEX);
  if (id == MPU_ID_6500) {
    mpuIs6050 = false;
    mpuName = "MPU-6500";
  } else if (id == MPU_ID_6050) {
    mpuIs6050 = true;
    mpuName = "MPU-6050";
  } else {
    Serial.println("MPU ERROR: unexpected chip ID; driver not started.");
    return false;
  }
  Serial.print("MPU detected: ");
  Serial.println(mpuName);

  if (!i2cWriteByte(MPU_ADDR, REG_PWR_MGMT_1, 0x80)) {
    Serial.println("MPU ERROR: reset write failed.");
    return false;
  }
  delay(100);
  if (!i2cWriteByte(MPU_ADDR, REG_PWR_MGMT_1, 0x01)) {
    Serial.println("MPU ERROR: wake-up write failed.");
    return false;
  }
  delay(30);

  uint8_t pwr = 0;
  if (!i2cReadBytes(MPU_ADDR, REG_PWR_MGMT_1, &pwr, 1) || (pwr & 0x40)) {
    Serial.println("MPU ERROR: wake-up check failed.");
    return false;
  }

  if (!i2cWriteByte(MPU_ADDR, REG_CONFIG, 0x03) ||
      !i2cWriteByte(MPU_ADDR, REG_ACCEL_CONFIG, 0x00) ||
      !i2cWriteByte(MPU_ADDR, REG_GYRO_CONFIG, 0x00)) {
    Serial.println("MPU ERROR: configuration write failed.");
    return false;
  }
  delay(10);

  uint8_t cfg = 0xFF;
  uint8_t accCfg = 0xFF;
  uint8_t gyrCfg = 0xFF;
  if (!i2cReadBytes(MPU_ADDR, REG_CONFIG, &cfg, 1) ||
      !i2cReadBytes(MPU_ADDR, REG_ACCEL_CONFIG, &accCfg, 1) ||
      !i2cReadBytes(MPU_ADDR, REG_GYRO_CONFIG, &gyrCfg, 1)) {
    Serial.println("MPU ERROR: configuration readback failed.");
    return false;
  }
  if (cfg != 0x03 || accCfg != 0x00 || gyrCfg != 0x00) {
    Serial.println("MPU ERROR: configuration readback did not match.");
    return false;
  }

  uint8_t burst[14];
  if (!i2cReadBytes(MPU_ADDR, REG_ACCEL_XOUT_H, burst, sizeof(burst))) {
    Serial.println("MPU ERROR: sample burst read failed.");
    return false;
  }
  Serial.println("MPU: configured +/-2 g, +/-250 deg/s, DLPF 3");
  return true;
}

// ---------------- MPU DATA READ ----------------
bool readMPU(MpuReading &r) {
  uint8_t b[14];
  if (!i2cReadBytes(MPU_ADDR, REG_ACCEL_XOUT_H, b, sizeof(b))) {
    return false;
  }

  int16_t ax = (int16_t)(((uint16_t)b[0] << 8) | b[1]);
  int16_t ay = (int16_t)(((uint16_t)b[2] << 8) | b[3]);
  int16_t az = (int16_t)(((uint16_t)b[4] << 8) | b[5]);
  int16_t t  = (int16_t)(((uint16_t)b[6] << 8) | b[7]);
  int16_t gx = (int16_t)(((uint16_t)b[8] << 8) | b[9]);
  int16_t gy = (int16_t)(((uint16_t)b[10] << 8) | b[11]);
  int16_t gz = (int16_t)(((uint16_t)b[12] << 8) | b[13]);

  r.ax = ((float)ax / ACCEL_LSB_PER_G) * GRAVITY_MS2;
  r.ay = ((float)ay / ACCEL_LSB_PER_G) * GRAVITY_MS2;
  r.az = ((float)az / ACCEL_LSB_PER_G) * GRAVITY_MS2;
  r.gx = ((float)gx / GYRO_LSB_PER_DPS) * DEG_TO_RAD;
  r.gy = ((float)gy / GYRO_LSB_PER_DPS) * DEG_TO_RAD;
  r.gz = ((float)gz / GYRO_LSB_PER_DPS) * DEG_TO_RAD;

  if (mpuIs6050) {
    r.tempC = ((float)t / TEMP_6050_SCALE) + TEMP_6050_OFFSET;
  } else {
    r.tempC = ((float)t / TEMP_6500_SCALE) + TEMP_6500_OFFSET;
  }
  return true;
}

// ---------------- ENVIRONMENTAL WARNING HYSTERESIS ----------------
void updateWarning(bool valid, float value, float warningLimit, float clearLimit,
                   bool &warning, uint8_t &highCount, uint8_t &clearCount) {
  if (!valid) {
    return; // Invalid readings must not count toward warn or clear.
  }

  if (value >= warningLimit) {
    if (highCount < WARNING_CONFIRM_READINGS) {
      ++highCount;
    }
    clearCount = 0;
    if (highCount >= WARNING_CONFIRM_READINGS) {
      warning = true;
    }
  } else if (value <= clearLimit) {
    if (clearCount < CLEAR_CONFIRM_READINGS) {
      ++clearCount;
    }
    highCount = 0;
    if (clearCount >= CLEAR_CONFIRM_READINGS) {
      warning = false;
    }
  } else {
    // Hysteresis band: keep the current warning state.
    highCount = 0;
    clearCount = 0;
  }
}

void readDHTIfDue(uint32_t now) {
  if ((uint32_t)(now - lastDhtMs) < DHT_INTERVAL_MS) {
    return;
  }
  lastDhtMs = now;

  float t = dht.readTemperature();
  float h = dht.readHumidity();
  dhtReadingValid = !isnan(t) && !isnan(h);
  if (dhtReadingValid) {
    ambientTempC = t;
    relativeHumidity = h;
    ++envSampleId;
  }

  updateWarning(dhtReadingValid, t, TEMP_WARNING_C, TEMP_CLEAR_C,
                tempWarning, tempHighCount, tempClearCount);
  updateWarning(dhtReadingValid, h, HUMIDITY_WARNING_PCT, HUMIDITY_CLEAR_PCT,
                humidityWarning, humidityHighCount, humidityClearCount);
}

// ---------------- FALL DETECTION ----------------
float vectorAngleDegrees(float ax, float ay, float az,
                         float bx, float by, float bz) {
  float aMag = sqrtf(ax * ax + ay * ay + az * az);
  float bMag = sqrtf(bx * bx + by * by + bz * bz);
  if (aMag < 0.001f || bMag < 0.001f) {
    return 0.0f;
  }

  float cosine = (ax * bx + ay * by + az * bz) / (aMag * bMag);
  if (cosine > 1.0f) cosine = 1.0f;
  if (cosine < -1.0f) cosine = -1.0f;
  return acosf(cosine) * RAD_TO_DEG;
}

const char *fallStageText() {
  if (fallAlertLatched) return "ALERT LATCHED";
  if (rotationTestAlert) return "ROTATION TEST ALERT";
  if (rotationTestArmed) return "ROTATE TEST ARMED";
  switch (fallStage) {
    case FALL_WAIT_ORIENTATION: return "CHECK POSTURE";
    case FALL_WAIT_INACTIVITY: return "CHECK STILLNESS";
    default: return "MONITORING";
  }
}

// Contract values understood by the backend for hardware telemetry.
const char *fallStateCode() {
  if (fallAlertLatched) return "ALERT_LATCHED";
  switch (fallStage) {
    case FALL_WAIT_ORIENTATION: return "CHECK_POSTURE";
    case FALL_WAIT_INACTIVITY: return "CHECK_STILLNESS";
    default: return "MONITORING";
  }
}

void updateRotationTest(uint32_t now) {
  if (!rotationTestArmed) return;

  if ((int32_t)(now - rotationTestUntilMs) >= 0) {
    rotationTestArmed = false;
    rotationTestStillTimerRunning = false;
    Serial.println("ROTATION TEST: timed out; no alert triggered.");
    return;
  }

  const float accelG = accelerationMagnitude / GRAVITY_MS2;
  if (accelG < POSTURE_MIN_G || accelG > POSTURE_MAX_G) {
    rotationTestStillTimerRunning = false;
    return;
  }

  const float angle = vectorAngleDegrees(rotationTestBaselineAx,
                                         rotationTestBaselineAy,
                                         rotationTestBaselineAz,
                                         mpuReading.ax,
                                         mpuReading.ay,
                                         mpuReading.az);

  if (angle < ORIENTATION_CHANGE_DEG) {
    rotationTestStillTimerRunning = false;
    return;
  }

  if (gyroMagnitude > INACTIVITY_GYRO_RAD_S) {
    rotationTestStillTimerRunning = false;
    return;
  }

  if (!rotationTestStillTimerRunning) {
    rotationTestStillStartMs = now;
    rotationTestStillTimerRunning = true;
  } else if ((uint32_t)(now - rotationTestStillStartMs) >= INACTIVITY_CONFIRM_MS) {
    rotationTestAlert = true;
    rotationTestArmed = false;
    rotationTestStillTimerRunning = false;
    Serial.println("ROTATION TEST ALERT: rotated 45 degrees and held still.");
  }
}

void updateFallDetector(uint32_t now) {
  accelerationMagnitude = sqrtf(mpuReading.ax * mpuReading.ax +
                                mpuReading.ay * mpuReading.ay +
                                mpuReading.az * mpuReading.az);
  gyroMagnitude = sqrtf(mpuReading.gx * mpuReading.gx +
                        mpuReading.gy * mpuReading.gy +
                        mpuReading.gz * mpuReading.gz);

  const float accelG = accelerationMagnitude / GRAVITY_MS2;

  if (fallAlertLatched) {
    return;
  }

  if (fallStage == FALL_MONITORING) {
    // Track a slowly changing gravity direction while the device is not in a
    // strong impact. This gives the fall check a pre-event posture reference.
    if (accelG >= 0.65f && accelG <= 1.35f && gyroMagnitude < 1.0f) {
      if (!orientationBaselineReady) {
        baselineAx = mpuReading.ax;
        baselineAy = mpuReading.ay;
        baselineAz = mpuReading.az;
        orientationBaselineReady = true;
      } else {
        const float alpha = 0.05f;
        baselineAx = (1.0f - alpha) * baselineAx + alpha * mpuReading.ax;
        baselineAy = (1.0f - alpha) * baselineAy + alpha * mpuReading.ay;
        baselineAz = (1.0f - alpha) * baselineAz + alpha * mpuReading.az;
      }
    }

    if (accelerationMagnitude >= IMPACT_THRESHOLD_G * GRAVITY_MS2 &&
        orientationBaselineReady) {
      impactBaselineAx = baselineAx;
      impactBaselineAy = baselineAy;
      impactBaselineAz = baselineAz;
      fallSequenceStartMs = now;
      inactivityTimerRunning = false;
      fallStage = FALL_WAIT_ORIENTATION;
      Serial.print("FALL CHECK: impact detected at ");
      Serial.print(accelG, 2);
      Serial.println(" g; checking orientation.");
    }
    return;
  }

  if (fallStage == FALL_WAIT_ORIENTATION) {
    if ((uint32_t)(now - fallSequenceStartMs) > ORIENTATION_DEADLINE_MS) {
      fallStage = FALL_MONITORING;
      Serial.print("FALL CHECK: no posture change within ");
      Serial.print(ORIENTATION_DEADLINE_MS);
      Serial.println(" ms; continuing monitoring.");
      return;
    }

    if (accelG >= POSTURE_MIN_G && accelG <= POSTURE_MAX_G) {
      float angle = vectorAngleDegrees(impactBaselineAx, impactBaselineAy,
                                       impactBaselineAz,
                                       mpuReading.ax, mpuReading.ay,
                                       mpuReading.az);
      if (angle >= ORIENTATION_CHANGE_DEG) {
        orientationDetectedMs = now;
        inactivityStartMs = now;
        inactivityTimerRunning = false;
        fallStage = FALL_WAIT_INACTIVITY;
        Serial.print("FALL CHECK: orientation changed by ");
        Serial.print(angle, 1);
        Serial.print(" degrees after ");
        Serial.print((uint32_t)(now - fallSequenceStartMs));
        Serial.println(" ms; checking stillness.");
      }
    }
    return;
  }

  if (fallStage == FALL_WAIT_INACTIVITY) {
    if ((uint32_t)(now - orientationDetectedMs) > FALL_SEQUENCE_TIMEOUT_MS) {
      fallStage = FALL_MONITORING;
      inactivityTimerRunning = false;
      Serial.print("FALL CHECK: stillness not confirmed within ");
      Serial.print(FALL_SEQUENCE_TIMEOUT_MS);
      Serial.println(" ms; monitoring resumed.");
      return;
    }

    const bool stablePosture =
        accelG >= POSTURE_MIN_G && accelG <= POSTURE_MAX_G &&
        gyroMagnitude <= INACTIVITY_GYRO_RAD_S;

    if (stablePosture) {
      if (!inactivityTimerRunning) {
        inactivityStartMs = now;
        inactivityTimerRunning = true;
        Serial.print("FALL CHECK: stillness timer started (accel ");
        Serial.print(accelG, 2);
        Serial.print(" g, gyro ");
        Serial.print(gyroMagnitude, 2);
        Serial.println(" rad/s).");
      } else if ((uint32_t)(now - inactivityStartMs) >= INACTIVITY_CONFIRM_MS) {
        fallAlertLatched = true;
        fallStage = FALL_MONITORING;
        fallIncidentId = String("FALL-") + DEVICE_ID + "-" + String(now);
        Serial.print("FALL ALERT: incident ");
        Serial.print(fallIncidentId);
        Serial.println(" latched (impact, posture change, stillness).");
      }
    } else {
      if (inactivityTimerRunning) {
        Serial.println("FALL CHECK: stillness interrupted; timer reset.");
      }
      inactivityTimerRunning = false;
    }
  }
}

// Runs the real detector state machine with synthetic samples. No motion is
// needed; the simulated alert is cleared before returning so nothing is
// reported to the backend and the buzzer stays quiet.
void runFallSelfTest(uint32_t now) {
  if (fallAlertLatched) {
    Serial.println("SELF TEST: refused; a fall alert is latched. Send R first.");
    return;
  }
  if (fallStage != FALL_MONITORING) {
    Serial.println("SELF TEST: refused; detector is mid-sequence. Send R first.");
    return;
  }

  const MpuReading saved = mpuReading;
  Serial.println("SELF TEST: synthetic fall sequence (no motion required).");

  MpuReading r = {0.0f, 0.0f, GRAVITY_MS2, 0.0f, 0.0f, 0.0f, NAN};
  for (uint32_t t = now; t < now + 400; t += 20) {
    mpuReading = r;
    updateFallDetector(t);
  }

  const uint32_t impactMs = now + 500;
  r.ax = 0.0f;
  r.ay = 0.0f;
  r.az = 3.2f * GRAVITY_MS2;
  mpuReading = r;
  updateFallDetector(impactMs);

  const uint32_t orientMs = impactMs + 100;
  r.ax = GRAVITY_MS2;
  r.ay = 0.0f;
  r.az = 0.0f;
  mpuReading = r;
  updateFallDetector(orientMs);

  bool latched = false;
  for (uint32_t t = orientMs + 100; t <= orientMs + 2000; t += 100) {
    mpuReading = r;
    updateFallDetector(t);
    if (fallAlertLatched) {
      latched = true;
      break;
    }
  }

  if (latched) {
    Serial.print("SELF TEST PASSED: sequence latched as ");
    Serial.println(fallIncidentId);

    // Exercise the local alert outputs while the loop is blocked, so no
    // ALERT_LATCHED telemetry can be built and nothing reaches the backend.
    Serial.println("SELF TEST: exercising buzzer pattern and test screen for ~1.5 s.");
    const bool savedMuted = buzzerMuted;
    buzzerMuted = false;
    if (oledOK) {
      display.clearDisplay();
      display.setTextSize(1);
      display.setTextColor(SSD1306_WHITE);
      display.setCursor(0, 0);
      display.println("SURAKSHA-X SELF TEST");
      display.println();
      display.println("SIMULATED FALL");
      display.println("BUZZER + OLED TEST");
      display.println("NOT A REAL ALERT");
      display.display();
    }
    for (uint32_t t = 0; t < 1500; t += 20) {
      updateBuzzer(t);
      delay(20);
    }
    digitalWrite(BUZZER_PIN, LOW);
    buzzerMuted = savedMuted;
    lastDisplayMs = 0;
    Serial.println("SELF TEST: buzzer stopped; nothing was sent to the backend.");
  } else {
    Serial.println("SELF TEST FAILED: sequence did not reach ALERT_LATCHED.");
  }

  fallAlertLatched = false;
  fallIncidentId = "";
  fallStage = FALL_MONITORING;
  inactivityTimerRunning = false;
  orientationDetectedMs = 0;
  inactivityStartMs = 0;
  fallSequenceStartMs = 0;
  mpuReading = saved;
  accelerationMagnitude = sqrtf(saved.ax * saved.ax + saved.ay * saved.ay +
                                 saved.az * saved.az);
  gyroMagnitude = sqrtf(saved.gx * saved.gx + saved.gy * saved.gy +
                        saved.gz * saved.gz);
}

void readMPUIfDue(uint32_t now) {
  if (!mpuOK || (uint32_t)(now - lastMpuMs) < MPU_INTERVAL_MS) {
    return;
  }
  lastMpuMs = now;
  if (readMPU(mpuReading)) {
    updateFallDetector(now);
    updateRotationTest(now);
  } else {
    Serial.println("MPU READ ERROR: I2C burst failed.");
  }
}

// ---------------- STATUS TEXT ----------------
const char *environmentStatusText() {
  if (tempWarning && humidityWarning) return "HIGH TEMP + HUMIDITY";
  if (tempWarning) return "HIGH TEMPERATURE";
  if (humidityWarning) return "HIGH HUMIDITY";
  if (!dhtReadingValid) return "DHT READ ERROR";
  return "NORMAL";
}

const char *systemStatusText() {
  if (buzzerTestMode == BUZZER_TEST_ENVIRONMENT) return "BUZZER TEST: ENV";
  if (buzzerTestMode == BUZZER_TEST_FALL) return "BUZZER TEST: FALL";
  if (buzzerTestMode == BUZZER_TEST_COMBINED) return "BUZZER TEST: BOTH";

  const bool envAlert = tempWarning || humidityWarning;
  if (rotationTestArmed && envAlert) return "ROTATE TEST + ENV";
  if (rotationTestArmed) return "ROTATE TEST ARMED";
  if (fallAlertLatched && envAlert) return "FALL + ENV ALERT";
  if (rotationTestAlert && envAlert) return "ROTATE TEST + ENV";
  if (rotationTestAlert) return "ROTATION TEST ALERT";
  if (fallAlertLatched) return "FALL ALERT";
  if (tempWarning && humidityWarning) return "TEMP + HUMIDITY";
  if (tempWarning) return "HIGH TEMP WARNING";
  if (humidityWarning) return "HIGH HUMIDITY";
  if (!dhtReadingValid) return "SENSOR READ ERROR";
  return "NORMAL";
}

// ---------------- NON-BLOCKING BUZZER ----------------
enum AlertMode {
  ALERT_OFF,
  ALERT_ENVIRONMENT,
  ALERT_FALL,
  ALERT_COMBINED
};

uint8_t activeAlertMode() {
  if (buzzerTestMode == BUZZER_TEST_ENVIRONMENT) return ALERT_ENVIRONMENT;
  if (buzzerTestMode == BUZZER_TEST_FALL) return ALERT_FALL;
  if (buzzerTestMode == BUZZER_TEST_COMBINED) return ALERT_COMBINED;

  const bool envAlert = tempWarning || humidityWarning;
  const bool fallOrTestAlert = fallAlertLatched || rotationTestAlert;
  if (fallOrTestAlert && envAlert) return ALERT_COMBINED;
  if (fallOrTestAlert) return ALERT_FALL;
  if (envAlert) return ALERT_ENVIRONMENT;
  return ALERT_OFF;
}

void updateBuzzer(uint32_t now) {
  if (buzzerTestMode != BUZZER_TEST_NONE &&
      (int32_t)(now - buzzerTestUntilMs) >= 0) {
    buzzerTestMode = BUZZER_TEST_NONE;
  }

  const uint8_t mode = activeAlertMode();

  // Re-arm the mute automatically once no alert condition remains.
  if (mode == ALERT_OFF && buzzerMuted) {
    buzzerMuted = false;
    Serial.println("BUZZER: alert cleared; mute re-armed automatically.");
  }

  bool buzzerOn = false;
  if (!buzzerMuted) {
    if (mode == ALERT_ENVIRONMENT) {
      const uint32_t phase = now % 1200;
      buzzerOn = phase < 140;                    // One short beep per cycle
    } else if (mode == ALERT_FALL) {
      const uint32_t phase = now % 1400;
      buzzerOn = (phase < 130) || (phase >= 260 && phase < 390) ||
                 (phase >= 520 && phase < 650);  // Three urgent short beeps
    } else if (mode == ALERT_COMBINED) {
      const uint32_t phase = now % 1800;
      buzzerOn = (phase < 120) || (phase >= 200 && phase < 320) ||
                 (phase >= 400 && phase < 520) ||
                 (phase >= 700 && phase < 1100); // Short group plus long beep
    }
  }
  digitalWrite(BUZZER_PIN, buzzerOn ? HIGH : LOW);
}

// ---------------- BUZZER MUTE CONTROL ----------------
void applyBuzzerAction(const String &action, const char *source) {
  if (action.equalsIgnoreCase("MUTE")) {
    buzzerMuted = true;
    digitalWrite(BUZZER_PIN, LOW);
    Serial.print("BUZZER: MUTED via ");
    Serial.print(source);
    Serial.println(" (sensing and fall detection continue).");
  } else if (action.equalsIgnoreCase("UNMUTE")) {
    buzzerMuted = false;
    Serial.print("BUZZER: UNMUTED via ");
    Serial.print(source);
    Serial.println(" (sound resumes immediately if an alert is active).");
  }
}

// ---------------- SERIAL COMMANDS ----------------
void printHelp() {
  Serial.println("Commands: MUTE / UNMUTE (newline), E=env test, F=fall test,");
  Serial.println("          C=combined test, T=rotation demo, V=fall sequence self-test,");
  Serial.println("          X=stop test, R=clear alert.");
}

void handleSerialLine(String line, uint32_t now) {
  line.trim();
  if (line.isEmpty()) return;

  if (line.equalsIgnoreCase("MUTE") || line.equalsIgnoreCase("UNMUTE")) {
    applyBuzzerAction(line, "USB serial");
    return;
  }

  if (line.length() != 1) return;

  const char command = line[0];
  switch (command) {
    case 'E':
    case 'e':
      buzzerTestMode = BUZZER_TEST_ENVIRONMENT;
      buzzerTestUntilMs = now + 10000;
      Serial.println("BUZZER TEST: environmental pattern for 10 seconds.");
      break;
    case 'F':
    case 'f':
      buzzerTestMode = BUZZER_TEST_FALL;
      buzzerTestUntilMs = now + 10000;
      Serial.println("BUZZER TEST: fall pattern for 10 seconds.");
      break;
    case 'C':
    case 'c':
      buzzerTestMode = BUZZER_TEST_COMBINED;
      buzzerTestUntilMs = now + 10000;
      Serial.println("BUZZER TEST: combined pattern for 10 seconds.");
      break;
    case 'T':
    case 't':
      if (mpuOK && orientationBaselineReady &&
          accelerationMagnitude >= POSTURE_MIN_G * GRAVITY_MS2 &&
          accelerationMagnitude <= POSTURE_MAX_G * GRAVITY_MS2) {
        rotationTestBaselineAx = mpuReading.ax;
        rotationTestBaselineAy = mpuReading.ay;
        rotationTestBaselineAz = mpuReading.az;
        rotationTestArmed = true;
        rotationTestAlert = false;
        rotationTestStillTimerRunning = false;
        rotationTestUntilMs = now + ROTATION_TEST_TIMEOUT_MS;
        Serial.println("ROTATION TEST ARMED for 30 seconds.");
        Serial.println("Rotate the board at least 45 degrees, then hold it still.");
        Serial.println("This tests rotation and buzzer only; it is not fall detection.");
      } else {
        Serial.println("ROTATION TEST not armed. Hold the MPU still, then send T again.");
      }
      break;
    case 'V':
    case 'v':
      runFallSelfTest(now);
      break;
    case 'X':
    case 'x':
      buzzerTestMode = BUZZER_TEST_NONE;
      Serial.println("BUZZER TEST: stopped.");
      break;
    case 'R':
    case 'r':
      fallAlertLatched = false;
      fallIncidentId = "";
      rotationTestAlert = false;
      rotationTestArmed = false;
      rotationTestStillTimerRunning = false;
      fallStage = FALL_MONITORING;
      inactivityTimerRunning = false;
      Serial.println("FALL/ROTATION TEST ALERT: cleared by command.");
      break;
    case '?':
      printHelp();
      break;
    default:
      break;
  }
}

String serialLineBuffer = "";

bool isSingleCharCommand(char c) {
  switch (c) {
    case 'E': case 'e': case 'F': case 'f': case 'C': case 'c':
    case 'T': case 't': case 'V': case 'v': case 'X': case 'x':
    case 'R': case 'r': case '?':
      return true;
    default:
      return false;
  }
}

void processSerialCommands(uint32_t now) {
  while (Serial.available() > 0) {
    const char c = (char)Serial.read();
    if (c == '\r') continue;
    if (c == '\n') {
      handleSerialLine(serialLineBuffer, now);
      serialLineBuffer = "";
    } else if (serialLineBuffer.length() == 0 && isSingleCharCommand(c)) {
      // Keep the original single-key test behavior when no line ending is set.
      handleSerialLine(String(c), now);
    } else if (serialLineBuffer.length() < 32) {
      serialLineBuffer += c;
    }
  }
}

// ---------------- OLED DISPLAY ----------------
void updateDisplay(uint32_t now) {
  if (!oledOK || (uint32_t)(now - lastDisplayMs) < DISPLAY_INTERVAL_MS) {
    return;
  }
  lastDisplayMs = now;

  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(0, 0);
  display.println("SURAKSHA-X");

  display.print("Air T: ");
  if (dhtReadingValid) {
    display.print(ambientTempC, 1);
    display.println(" C");
  } else {
    display.println("READ ERROR");
  }

  display.print("Air RH: ");
  if (dhtReadingValid) {
    display.print(relativeHumidity, 1);
    display.println(" %");
  } else {
    display.println("READ ERROR");
  }

  display.print("Accel: ");
  if (mpuOK) {
    display.print(accelerationMagnitude, 1);
    display.println(" m/s2");
  } else {
    display.println("MPU ERROR");
  }

  display.print("Fall: ");
  display.println(mpuOK ? fallStageText() : "MPU ERROR");
  display.print("Env: ");
  display.println(environmentStatusText());
  display.print("System: ");
  display.println(systemStatusText());
  display.print("Buzzer: ");
  display.println(buzzerMuted ? "MUTED" : "ARMED");
  display.display();
}

// ---------------- TELEMETRY ----------------
String buildTelemetryJson() {
  JsonDocument doc;
  doc["deviceId"] = DEVICE_ID;
  doc["firmwareVersion"] = FIRMWARE_VERSION;
  doc["uptimeMs"] = millis();

  if (dhtReadingValid) {
    doc["temperature"] = ambientTempC;
    doc["humidity"] = relativeHumidity;
  } else {
    doc["temperature"] = nullptr;
    doc["humidity"] = nullptr;
  }

  if (mpuOK) {
    doc["accelerationX"] = mpuReading.ax;
    doc["accelerationY"] = mpuReading.ay;
    doc["accelerationZ"] = mpuReading.az;
    doc["gyroscopeX"] = mpuReading.gx;
    doc["gyroscopeY"] = mpuReading.gy;
    doc["gyroscopeZ"] = mpuReading.gz;
    doc["accelerationMagnitude"] = accelerationMagnitude;
    doc["mpuModel"] = mpuName;
  } else {
    doc["accelerationX"] = nullptr;
    doc["accelerationY"] = nullptr;
    doc["accelerationZ"] = nullptr;
    doc["gyroscopeX"] = nullptr;
    doc["gyroscopeY"] = nullptr;
    doc["gyroscopeZ"] = nullptr;
    doc["accelerationMagnitude"] = nullptr;
    doc["mpuModel"] = "NOT_DETECTED";
  }

  doc["impactDetected"] = fallAlertLatched || fallStage != FALL_MONITORING;
  doc["environmentStatus"] = environmentStatusText();
  doc["movementStatus"] = fallStateCode();
  doc["overallStatus"] = systemStatusText();
  doc["fallState"] = fallStateCode();
  doc["fallIncidentId"] = fallAlertLatched ? fallIncidentId : "";
  doc["envSampleId"] = envSampleId;
  doc["buzzerMuted"] = buzzerMuted;

  doc["dhtConnected"] = dhtReadingValid;
  doc["mpuConnected"] = mpuOK;
  doc["oledConnected"] = oledOK;
  doc["buzzerConnected"] = true;

  String out;
  serializeJson(doc, out);
  return out;
}

void printSerialReport(uint32_t now) {
  if ((uint32_t)(now - lastSerialReportMs) < SERIAL_REPORT_INTERVAL_MS) {
    return;
  }
  lastSerialReportMs = now;

  Serial.println();
  Serial.println("------ SURAKSHA-X LIVE TEST ------");
  if (dhtReadingValid) {
    Serial.print("AMBIENT TEMP: ");
    Serial.print(ambientTempC, 1);
    Serial.println(" C");
    Serial.print("RELATIVE HUMIDITY: ");
    Serial.print(relativeHumidity, 1);
    Serial.println(" %");
  } else {
    Serial.println("DHT22: READ ERROR (no valid ambient reading yet)");
  }

  if (mpuOK) {
    Serial.print("MPU: ");
    Serial.println(mpuName);
    Serial.print("ACCEL: X=");
    Serial.print(mpuReading.ax, 2);
    Serial.print(" Y=");
    Serial.print(mpuReading.ay, 2);
    Serial.print(" Z=");
    Serial.print(mpuReading.az, 2);
    Serial.println(" m/s^2");
    Serial.print("TOTAL ACCELERATION: ");
    Serial.print(accelerationMagnitude, 2);
    Serial.println(" m/s^2");
  } else {
    Serial.println("MPU: NOT READY");
  }

  Serial.print("FALL: ");
  Serial.println(mpuOK ? fallStageText() : "UNAVAILABLE");
  Serial.print("ENVIRONMENT: ");
  Serial.println(environmentStatusText());
  Serial.print("SYSTEM: ");
  Serial.println(systemStatusText());
  Serial.print("BUZZER: ");
  Serial.println(buzzerMuted ? "MUTED" : "ARMED");
  Serial.println("----------------------------------");
}

// ---------------- OPTIONAL WI-FI ----------------
#if ENABLE_WIFI_MODE
bool wifiConnected = false;
uint32_t lastWifiAttemptMs = 0;
uint32_t lastWifiPollMs = 0;

// Hand-off between the sensing loop (core 1) and the network task (core 0).
// Only the newest JSON is kept so a slow HTTPS POST never stalls sampling.
QueueHandle_t telemetryQueue = nullptr;
const size_t TELEMETRY_JSON_MAX = 768;

#if BACKEND_USE_HTTPS
WiFiClientSecure tlsClient;
bool clockReady = false;
uint32_t lastClockAttemptMs = 0;
uint32_t lastClockWarnMs = 0;

bool requireDeviceToken() {
  if (DEVICE_TOKEN[0] != '\0') return true;
  static bool warned = false;
  if (!warned) {
    Serial.println("HTTPS: DEVICE_TOKEN is missing in secrets.h; cloud telemetry is disabled.");
    warned = true;
  }
  return false;
}

void ensureClock(uint32_t now) {
  if (clockReady) return;
  if ((uint32_t)(now - lastClockAttemptMs) >= 5000) {
    lastClockAttemptMs = now;
    configTime(0, 0, "pool.ntp.org", "time.google.com");
    if (time(nullptr) >= 1700000000) {
      clockReady = true;
      Serial.println("HTTPS: clock synchronized for certificate validation.");
      return;
    }
  }
  if ((uint32_t)(now - lastClockWarnMs) >= 30000) {
    lastClockWarnMs = now;
    Serial.println("HTTPS: waiting for NTP clock before sending telemetry.");
  }
}
#endif

void connectWifi() {
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  Serial.print("WiFi: connecting to ");
  Serial.println(WIFI_SSID);

  const uint32_t start = millis();
  while (WiFi.status() != WL_CONNECTED &&
         (uint32_t)(millis() - start) < WIFI_CONNECT_TIMEOUT_MS) {
    delay(250);
    Serial.print(".");
  }
  Serial.println();

  wifiConnected = (WiFi.status() == WL_CONNECTED);
  if (wifiConnected) {
    Serial.print("WiFi: connected, IP ");
    Serial.println(WiFi.localIP());
    Serial.print("WiFi backend: ");
    Serial.println(BACKEND_URL);
  } else {
    Serial.println("WiFi: not connected; USB serial telemetry continues.");
  }
}

void ensureWifi(uint32_t now) {
  if (WiFi.status() == WL_CONNECTED) {
    wifiConnected = true;
    return;
  }
  wifiConnected = false;
  if ((uint32_t)(now - lastWifiAttemptMs) < 10000) {
    return;
  }
  lastWifiAttemptMs = now;
  Serial.println("WiFi: reconnecting...");
  WiFi.disconnect();
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
}

void postTelemetry(const String &json) {
  if (!wifiConnected) return;
#if BACKEND_USE_HTTPS
  if (!clockReady || !requireDeviceToken()) return;
#endif

  HTTPClient http;
  const String url = String(BACKEND_URL) + BACKEND_TELEMETRY_PATH;
#if BACKEND_USE_HTTPS
  http.setTimeout(4000);
  if (!http.begin(tlsClient, url)) {
    Serial.println("HTTPS POST: begin failed.");
    return;
  }
  http.addHeader("X-Device-Token", DEVICE_TOKEN);
#else
  http.setTimeout(2000);
  if (!http.begin(url)) {
    Serial.println("WiFi POST: begin failed.");
    return;
  }
#endif
  http.addHeader("Content-Type", "application/json");
  const int code = http.POST(json);
  if (code < 0) {
    Serial.print("WiFi POST failed: ");
    Serial.println(http.errorToString(code));
  } else if (code < 200 || code >= 300) {
    Serial.print("WiFi POST HTTP ");
    Serial.println(code);
  } else {
    static bool successLogged = false;
    if (!successLogged) {
      Serial.print("WiFi POST accepted (HTTP ");
      Serial.print(code);
      Serial.println(").");
      successLogged = true;
    }
  }
  http.end();
}

void acknowledgeCommand(long commandId) {
#if BACKEND_USE_HTTPS
  if (!clockReady || !requireDeviceToken()) return;
#endif
  HTTPClient http;
  const String url = String(BACKEND_URL) + "/api/v1/device/commands/" + String(commandId) + "/ack";
#if BACKEND_USE_HTTPS
  http.setTimeout(4000);
  if (!http.begin(tlsClient, url)) return;
  http.addHeader("X-Device-Token", DEVICE_TOKEN);
#else
  http.setTimeout(2000);
  if (!http.begin(url)) return;
#endif
  http.addHeader("Content-Type", "application/json");

  JsonDocument doc;
  doc["deviceId"] = DEVICE_ID;
  doc["applied"] = true;
  doc["buzzerMuted"] = buzzerMuted;
  String body;
  serializeJson(doc, body);

  const int code = http.POST(body);
  if (code < 0) {
    Serial.print("WiFi ACK failed: ");
    Serial.println(http.errorToString(code));
  } else if (code < 200 || code >= 300) {
    Serial.print("WiFi ACK HTTP ");
    Serial.println(code);
  }
  http.end();
}

void pollWifiCommand(uint32_t now) {
  if (!wifiConnected || (uint32_t)(now - lastWifiPollMs) < WIFI_POLL_INTERVAL_MS) {
    return;
  }
  lastWifiPollMs = now;
#if BACKEND_USE_HTTPS
  if (!clockReady || !requireDeviceToken()) return;
#endif

  HTTPClient http;
  const String url = String(BACKEND_URL) + "/api/v1/device/commands?deviceId=" + DEVICE_ID;
#if BACKEND_USE_HTTPS
  http.setTimeout(4000);
  if (!http.begin(tlsClient, url)) return;
  http.addHeader("X-Device-Token", DEVICE_TOKEN);
#else
  http.setTimeout(2000);
  if (!http.begin(url)) return;
#endif

  const int code = http.GET();
  if (code == 200) {
    String payload = http.getString();
    payload.trim();
    if (payload.length() > 0 && payload != "null") {
      JsonDocument doc;
      if (!deserializeJson(doc, payload)) {
        const long commandId = doc["commandId"] | 0L;
        const String action = doc["action"] | "";
        if (commandId > 0 && action.length() > 0) {
          applyBuzzerAction(action, "WiFi command");
          acknowledgeCommand(commandId);
        }
      }
    }
  } else if (code < 0) {
    Serial.print("WiFi command poll failed: ");
    Serial.println(http.errorToString(code));
  } else if (code != 200) {
    Serial.print("WiFi command poll HTTP ");
    Serial.println(code);
  }
  http.end();
}

void enqueueTelemetry(const String &json) {
  if (telemetryQueue == nullptr) return;
  if (json.length() >= TELEMETRY_JSON_MAX) {
    Serial.println("WiFi: telemetry JSON too large; sample skipped.");
    return;
  }
  char buf[TELEMETRY_JSON_MAX];
  strncpy(buf, json.c_str(), sizeof(buf));
  if (xQueueOverwrite(telemetryQueue, buf) != pdTRUE) {
    Serial.println("WiFi: telemetry hand-off failed; sample skipped.");
  }
}

// All blocking network work runs here on core 0 so TLS handshakes and command
// polling cannot interrupt the 100 Hz MPU sampling on core 1.
void wifiTask(void *) {
  connectWifi();
  lastWifiAttemptMs = millis();
  for (;;) {
    const uint32_t now = millis();
    ensureWifi(now);
#if BACKEND_USE_HTTPS
    ensureClock(now);
#endif
    char buf[TELEMETRY_JSON_MAX];
    if (xQueueReceive(telemetryQueue, buf, 0) == pdTRUE) {
      postTelemetry(String(buf));
    }
    pollWifiCommand(millis());
    vTaskDelay(pdMS_TO_TICKS(50));
  }
}
#else
void ensureWifi(uint32_t) {}
void pollWifiCommand(uint32_t) {}
void postTelemetry(const String &) {}
#endif

// ---------------- SETUP ----------------
void setup() {
  Serial.begin(SERIAL_BAUD_RATE);
  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);
  delay(150);

  Serial.println();
  Serial.println("=================================");
  Serial.println(" SURAKSHA-X SENSOR TEST PROTOTYPE");
  Serial.println("=================================");
  printHelp();

  Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);
  // 400 kHz keeps the 1 Hz OLED refresh to ~20 ms instead of ~100 ms, so the
  // MPU sampler loses far fewer impact samples. SSD1306 and MPU-6500/6050
  // both support Fast Mode.
  Wire.setClock(400000);
  Serial.println("I2C: STARTED (SDA=21, SCL=22, 400 kHz)");

  dht.begin();
  Serial.println("DHT22: INITIALIZED (ambient air only)");

  oledOK = display.begin(SSD1306_SWITCHCAPVCC, OLED_I2C_ADDR);
  Serial.println(oledOK ? "OLED: READY" : "OLED: NOT DETECTED");

  mpuOK = initMPU();
  Serial.println(mpuOK ? "MPU: READY" : "MPU: NOT READY");
  Serial.println("Buzzer is quiet during normal startup.");
  Serial.println("=================================");

#if ENABLE_WIFI_MODE
#if BACKEND_USE_HTTPS
  tlsClient.setCACert(SURAKSHA_CLOUD_ROOT_CA);
  lastClockAttemptMs = millis() - 5000;
#endif
  telemetryQueue = xQueueCreate(1, TELEMETRY_JSON_MAX);
  if (telemetryQueue == nullptr) {
    Serial.println("WiFi: telemetry queue allocation failed; cloud telemetry disabled.");
  } else if (xTaskCreatePinnedToCore(wifiTask, "wifi", 12288, nullptr, 1, nullptr, 0) != pdPASS) {
    Serial.println("WiFi: network task creation failed; cloud telemetry disabled.");
  } else {
    Serial.println("WiFi: network task started on core 0; sensing stays on core 1.");
  }
#else
  Serial.println("WiFi: disabled (USB serial telemetry only).");
#endif

  const uint32_t now = millis();
  lastDhtMs = now - DHT_INTERVAL_MS; // Take the first DHT reading immediately.
  lastMpuMs = now - MPU_INTERVAL_MS;
  lastDisplayMs = now - DISPLAY_INTERVAL_MS;
  lastTelemetryMs = now - TELEMETRY_INTERVAL_MS;
  lastSerialReportMs = now - SERIAL_REPORT_INTERVAL_MS;
}

// ---------------- MAIN LOOP ----------------
void loop() {
  const uint32_t now = millis();

  processSerialCommands(now);
  readDHTIfDue(now);
  readMPUIfDue(now);
  updateBuzzer(now);

  if ((uint32_t)(now - lastTelemetryMs) >= TELEMETRY_INTERVAL_MS) {
    lastTelemetryMs = now;
    const String json = buildTelemetryJson();
    Serial.println(json);
#if ENABLE_WIFI_MODE
    enqueueTelemetry(json);
#endif
  }

  printSerialReport(now);
  updateDisplay(now);
}
