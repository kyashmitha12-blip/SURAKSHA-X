# SURAKSHA-X - Wearable Safety Monitoring Prototype

SURAKSHA-X combines a classic ESP32 sensor node, a Java 21 / Spring Boot backend, local MySQL 8 persistence, and a JavaFX desktop dashboard.

**Prototype disclaimer:** the thresholds, fall detector and SMS alerts are experimental. They are not certified occupational-safety or medical limits. The DHT22 measures surrounding air, not body temperature.

## Hardware (Classic ESP32 DevKit V1)

Target board: **ESP32 Dev Module / DOIT ESP32 DEVKIT V1**. Do not select an ESP32-S3 profile.

| Component | GPIO |
|---|---|
| DHT22 DATA | 4 |
| Buzzer signal | 25 |
| I2C SDA (MPU + OLED) | 21 |
| I2C SCL (MPU + OLED) | 22 |
| OLED address | 0x3C |
| MPU-6500 / MPU-6050 address | 0x68 |

## Environment Thresholds (Prototype)

- Temperature warning at **>= 35°C**, clear at **<= 34°C**.
- Relative humidity warning at **>= 80% RH**, clear at **<= 77% RH**.
- A warning starts after **2 consecutive valid readings** and clears after **3 consecutive valid readings** at/below the clear limit.
- Readings inside the hysteresis band keep the existing state. Invalid DHT22 readings never count.
- The same conditions drive the local ESP32 buzzer. There is no separate 39°C critical threshold.
- On startup the backend migrates legacy default rows (33/39°C, 75/90% RH) to the values above.

## Project Structure

- `start-suraksha.bat` - single-click Windows launcher (MySQL check, `.env`, backend, COM port, dashboard).
- `firmware/esp32_suraksha_x/` - classic ESP32 firmware (`config.h`, `secrets.example.h`, sketch).
- `suraksha-backend/` - Spring Boot 3.3 REST API, serial reader, risk engine, JPA/MySQL persistence.
- `suraksha-dashboard/` - JavaFX 21 dashboard (live charts, alerts, buzzer controls, SMS status).
- `database/schema.sql` - MySQL 8 schema (Hibernate also applies `ddl-auto=update`).

## ESP32 USB Serial (Default)

1. Open `firmware/esp32_suraksha_x/esp32_suraksha_x.ino` in Arduino IDE.
2. Install libraries: DHT sensor library, Adafruit Unified Sensor, Adafruit GFX, Adafruit SSD1306, ArduinoJson 7.
3. Select **ESP32 Dev Module**, your COM port, upload speed 921600, monitor 115200.
4. Upload, then close the Serial Monitor so the backend can open the port.
5. The sketch prints newline-terminated JSON telemetry and human-readable test lines. Only JSON lines are ingested.

Serial test commands: `E` / `F` / `C` buzzer patterns, `T` rotation demo, `X` stop test, `R` clear fall/test alert, `?` help.

## Optional Wi-Fi Telemetry

1. Copy `firmware/esp32_suraksha_x/secrets.example.h` to `secrets.h` and fill in Wi-Fi credentials and the **computer's LAN IP** (for example `192.168.1.23`). Never use `localhost` on the ESP32.
2. Set `ENABLE_WIFI_MODE` to `1` in `config.h`.
3. Start the backend so it listens on `0.0.0.0:8080` (default).
4. Flash the sketch. Telemetry posts to `http://<LAN-IP>:8080/api/v1/sensors/readings`.
5. Keep PC and ESP32 on the same trusted network. Do **not** port-forward or expose the backend to the internet.

USB serial keeps working when Wi-Fi is enabled. If Wi-Fi drops, the firmware retries and continues USB telemetry.

## Buzzer Mute / Unmute

- Dashboard buttons send `MUTE` / `UNMUTE` through the backend.
- USB mode: newline-terminated commands are written to the open serial port; telemetry confirms the applied state.
- Wi-Fi mode: the ESP32 polls `/api/v1/device/commands` and posts an acknowledgement to `/api/v1/device/commands/{id}/ack`.
- Mute only silences the buzzer; sensing and fall detection continue.
- The mute re-arms automatically when the active alert clears. Unmute restores sound immediately if an alert is still active.
- The dashboard shows PENDING / CONFIRMED / FAILED command status.

## Caregiver SMS (Twilio)

SMS is sent only for a **confirmed fall from hardware**, once per latched incident. Impact candidates, the rotation demo, simulation mode and repeated telemetry do not send SMS. The firmware generates a `fallIncidentId`; the backend stores it and refuses duplicates.

Development is dry-run by default:

```dotenv
SURAKSHA_NOTIFY_PROVIDER=TWILIO
SURAKSHA_NOTIFY_DRY_RUN=true
SURAKSHA_NOTIFY_RECIPIENT=+10000000000
SURAKSHA_TWILIO_ACCOUNT_SID=ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
SURAKSHA_TWILIO_AUTH_TOKEN=replace_with_env_value
SURAKSHA_TWILIO_FROM_NUMBER=+10000000000
```

- With `DRY_RUN=true` the backend performs no network call and records status `DRY_RUN`.
- To send a real SMS, deliberately set `DRY_RUN=false` and supply real values through environment variables. Never commit them.
- The dashboard shows the latest provider, masked recipient, status, time and error text under System & Hardware Diagnostics.

## Operating Modes

- **HARDWARE_USB** (default): USB serial -> backend -> MySQL -> dashboard.
- **HARDWARE_WIFI**: local-network HTTP ingestion from the ESP32.
- **SIMULATION**: isolated scenarios (`NORMAL`, `HEAT_WARNING`, `HIGH_HEAT_RISK`, `POTENTIAL_FALL`, `CONFIRMED_FALL`, `UNUSUAL_INACTIVITY`, `SENSOR_DISCONNECTED`, `MISSING_INVALID_DATA`). Simulation never sends SMS.

## Run in Eclipse

1. Import the parent Maven project (`pom.xml`) as an Existing Maven Project.
2. Use JDK 21 for both projects.
3. Backend: run `com.surakshax.backend.SurakshaBackendApplication` with environment variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (see `.env.example`). It listens on port 8080.
4. Dashboard: run `com.surakshax.dashboard.SurakshaDashboardApp` (JavaFX). If needed, add VM options:
   `--module-path <javafx-sdk>/lib --add-modules javafx.controls,javafx.fxml`
   or run `mvn -pl suraksha-dashboard javafx:run`.
5. Optional: set `SURAKSHA_BACKEND_URL=http://localhost:8080` if the backend uses another host/port.

## Safe Testing Without a Real SMS

1. Keep `SURAKSHA_NOTIFY_DRY_RUN=true` (the default). A confirmed hardware fall produces a `DRY_RUN` notification row and no message is sent.
2. Use Simulation -> `CONFIRMED_FALL` to see the dashboard fall state; simulation does not notify caregivers.
3. Use the firmware rotation demo (`T`) to verify the buzzer only; it never sends SMS.
4. Only after verifying the flow, set `DRY_RUN=false` with a test/verified recipient.

## Tests

```powershell
mvn test
```
