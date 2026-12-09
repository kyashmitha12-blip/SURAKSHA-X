#ifndef SURAKSHA_SECRETS_H
#define SURAKSHA_SECRETS_H

// Copy this file to secrets.h on your machine and fill in real values.
// secrets.h is intentionally not committed. Never commit real credentials.
// Backend mode, host and port live in config.h, not here.

#define WIFI_SSID "YOUR_WIFI_SSID"
#define WIFI_PASSWORD "YOUR_WIFI_PASSWORD"

// Same value as SURAKSHA_DEVICE_TOKEN in the backend environment
// (Railway service variables). Leave empty to disable cloud telemetry.
#define DEVICE_TOKEN ""

#endif
