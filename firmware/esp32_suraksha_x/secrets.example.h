#ifndef SURAKSHA_SECRETS_H
#define SURAKSHA_SECRETS_H

// Copy this file to secrets.h on your machine and fill in real values.
// secrets.h is intentionally not committed. Never commit real credentials.

#define WIFI_SSID "YOUR_WIFI_SSID"
#define WIFI_PASSWORD "YOUR_WIFI_PASSWORD"

// Choose ONE backend mode.

// Local Wi-Fi mode: plain HTTP to the PC running the backend.
#define BACKEND_USE_HTTPS 0
#define BACKEND_HOST "192.168.1.100"
#define BACKEND_PORT 8080
#define DEVICE_TOKEN ""

// Cloud HTTPS mode: comment out the local block above, then uncomment this.
// BACKEND_HOST must exactly match the certificate hostname (not an IP).
// Get the token from SURAKSHA_DEVICE_TOKEN in the server environment.
// Railway: use the generated host, e.g. "suraksha-x-production.up.railway.app"
// Oracle:  use your DNS name, e.g. "suraksha-x.duckdns.org"
// #define BACKEND_USE_HTTPS 1
// #define BACKEND_HOST "suraksha-x-production.up.railway.app"
// #define BACKEND_PORT 443
// #define DEVICE_TOKEN "PASTE_SURAKSHA_DEVICE_TOKEN_HERE"

#endif
