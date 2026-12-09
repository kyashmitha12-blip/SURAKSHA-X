#ifndef SURAKSHA_CONFIG_H
#define SURAKSHA_CONFIG_H

// Example configuration. Copy this file to config.h (ignored by git) and
// adjust only machine-specific values. Wi-Fi credentials and the device token
// belong in secrets.h (also ignored by git).

// USB serial telemetry is always enabled. Wi-Fi telemetry is optional.
// Keep ENABLE_WIFI_MODE at 0 for offline USB testing.
#define ENABLE_WIFI_MODE 1

// Optional private file (not committed). Copy secrets.example.h to secrets.h.
#if __has_include("secrets.h")
#include "secrets.h"
#endif

#ifndef WIFI_SSID
#define WIFI_SSID "CHANGE_ME"
#endif
#ifndef WIFI_PASSWORD
#define WIFI_PASSWORD "CHANGE_ME"
#endif
#ifndef DEVICE_TOKEN
#define DEVICE_TOKEN ""
#endif

// 1 = cloud HTTPS against the Railway backend (certificate-validated).
// 0 = local plain-HTTP backend on the PC LAN. Overridable from secrets.h.
#ifndef BACKEND_USE_HTTPS
#define BACKEND_USE_HTTPS 1
#endif

#define STR_HELPER(x) #x
#define STR(x) STR_HELPER(x)

#if BACKEND_USE_HTTPS
// Cloud mode: fixed public backend host and port; LAN overrides ignored.
#undef BACKEND_HOST
#undef BACKEND_PORT
#define BACKEND_HOST "backend-production-2bab67d7.up.railway.app"
#define BACKEND_PORT 443
#define BACKEND_SCHEME "https"
#define BACKEND_TELEMETRY_PATH "/api/v1/device/telemetry"
#else
// Local mode: LAN address of the PC running the backend, never localhost.
#ifndef BACKEND_HOST
#define BACKEND_HOST "192.168.1.100"
#endif
#ifndef BACKEND_PORT
#define BACKEND_PORT 8080
#endif
#define BACKEND_SCHEME "http"
#define BACKEND_TELEMETRY_PATH "/api/v1/sensors/readings"
#endif

#define BACKEND_URL BACKEND_SCHEME "://" BACKEND_HOST ":" STR(BACKEND_PORT)

// Device identification
#define DEVICE_ID "SURAKSHA-X-ESP32"
#define FIRMWARE_VERSION "3.0.0-classic-esp32"
#define SERIAL_BAUD_RATE 115200

// Classic ESP32 DevKit V1 (DOIT ESP32 DEVKIT V1) pin assignments
#define DHT_PIN 4
#define DHT_TYPE DHT22
#define I2C_SDA_PIN 21
#define I2C_SCL_PIN 22
#define BUZZER_PIN 25

// SSD1306 128x64 I2C OLED
#define OLED_WIDTH 128
#define OLED_HEIGHT 64
#define OLED_I2C_ADDR 0x3C

// Telemetry timing
#define TELEMETRY_INTERVAL_MS 1000
#define SERIAL_REPORT_INTERVAL_MS 2000
#define WIFI_POLL_INTERVAL_MS 2000
#define WIFI_CONNECT_TIMEOUT_MS 15000

#endif
