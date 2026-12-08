# SURAKSHA-X - Wearable Safety Monitoring Prototype

SURAKSHA-X combines a classic ESP32 sensor node, a Java 21 / Spring Boot backend, MySQL 8 persistence, a JavaFX desktop dashboard, and a React web dashboard. Locally the stack runs with Docker or Eclipse; publicly, the web dashboard is a static GitHub Pages site and the backend + MySQL run on Railway.

**Live deployment**

- **Public dashboard (no sign-in, read-only):** <https://kyashmitha12-blip.github.io/SURAKSHA-X/>
- **Backend API / health:** <https://backend-production-2bab67d7.up.railway.app> (health at `/actuator/health`)
- **Source repository:** <https://github.com/kyashmitha12-blip/SURAKSHA-X>

Dashboard viewing and read-only data (current status, sensor readings, alerts, history) need no login. Operator actions (buzzer, alert acknowledgement, threshold edits, simulation/serial controls) remain protected by the backend dashboard login. ESP32 telemetry and command polling always require the device token.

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

- `start-suraksha.bat` - single-click Windows launcher (MySQL check, `.env`, dashboard login prompt, backend, COM port, JavaFX dashboard).
- `firmware/esp32_suraksha_x/` - classic ESP32 firmware (`config.example.h`, `secrets.example.h`, sketch).
- `suraksha-backend/` - Spring Boot 3.3 REST API, serial reader, risk engine, JPA/MySQL persistence.
- `suraksha-dashboard/` - JavaFX 21 dashboard (live charts, alerts, buzzer controls, SMS status).
- `suraksha-web-dashboard/` - React + Vite web dashboard (read-only readings, risk status, fall alerts); deployed publicly on GitHub Pages and served by nginx for local Docker runs.
- `docker-compose.yml` - MySQL 8 + backend + web dashboard for local Docker runs.
- `database/schema.sql` - MySQL 8 schema (Hibernate also applies `ddl-auto=update`).

## Run with Docker (Windows)

Prerequisite: Docker Desktop with the Linux container engine running. Stop any Eclipse/JavaFX backend or other process on port 8080 first; this stack and Eclipse both use 8080.

```powershell
cd C:\Users\<you>\OneDrive\SURAKSHA-X\extracted\YashSuraksha
copy .env.example .env      # first run only; skip if .env already exists
docker compose up -d --build
docker compose ps
curl.exe http://localhost:8080/actuator/health
start http://localhost:3000
```

Open:

- **Web dashboard:** http://localhost:3000
- **Backend API / health:** http://localhost:8080/actuator/health

The dashboard is served by nginx, which proxies `/api/` and `/actuator/` to `backend:8080`. Keep the dashboard on the same origin; do not set `VITE_API_BASE_URL`. MySQL is private to the Compose network and persists in the `suraksha-x_mysql-data` volume. The local dashboard uses the same public read-only build as GitHub Pages, so it opens without a sign-in screen; enable the dashboard login (below) to use operator actions against the local backend.

`SURAKSHA_DASHBOARD_USER` and `SURAKSHA_DASHBOARD_PASSWORD` are optional for viewing: the web dashboard is public read-only and loads status, sensor readings, alerts and history without a sign-in screen. Set both variables to unlock operator actions (buzzer, alert acknowledgement, threshold edits, simulation/serial controls) through the API. If both are empty, those actions stay locked (HTTP 401) while reads remain public.

**Shutdown**

```powershell
docker compose down
```

Add `-v` only if you also want to delete the database volume (this deletes all stored readings). View logs with `docker compose logs -f backend` or `docker compose logs -f web`.

**Existing database volume:** if you change `MYSQL_APP_PASSWORD` in `.env` after MySQL has already initialized the volume, the existing MySQL user keeps the old password. Keep the current value, update the user manually, or remove the volume (data loss). A `.env` change alone does not rotate the existing database password.

**Device token:** the local Compose file leaves `SURAKSHA_DEVICE_TOKEN` empty by default, so `/api/v1/device/telemetry` and `/api/v1/device/commands` are disabled locally. Local LAN telemetry uses the unauthenticated `/api/v1/sensors/readings` endpoint and needs no token while the device token is empty. Once `SURAKSHA_DEVICE_TOKEN` is set, that LAN ingestion route requires `X-Device-Token` too; cloud telemetry uses `/api/v1/device/telemetry`.

Note: a Docker container cannot open the Windows COM port of the ESP32. For USB serial ingestion, run the backend from Eclipse instead (stop the Docker backend first). For Docker-based monitoring, use the ESP32 Wi-Fi local HTTP mode and point it at `http://<PC-LAN-IP>:8080`. For cloud, use HTTPS/device-token mode.

### Configuration and secrets

Copy `.env.example` to `.env` and change the placeholder passwords before real use:

```powershell
copy .env.example .env
notepad .env
```

- `.env`, `firmware/esp32_suraksha_x/secrets.h` and `firmware/esp32_suraksha_x/config.h` are ignored by git. Never commit real passwords, Wi-Fi details, phone numbers or Twilio tokens.
- Compose variables: `MYSQL_DATABASE`, `MYSQL_APP_USER`, `MYSQL_APP_PASSWORD`, `MYSQL_ROOT_PASSWORD`, plus optional `BACKEND_PORT` / `WEB_PORT` if 8080 or 3000 is already taken.
- Dashboard login: `SURAKSHA_DASHBOARD_USER` and `SURAKSHA_DASHBOARD_PASSWORD` are read only by the backend. They are optional for the public read-only dashboard and are required only for data-changing actions: alert acknowledgement, threshold updates, simulation/serial controls and the buzzer API. They are never passed to the Vite build or GitHub Pages.
- Device auth: `SURAKSHA_DEVICE_TOKEN` protects `/api/v1/device/telemetry`, `/api/v1/device/commands*`, and (when set) the legacy `/api/v1/sensors/readings` ingestion route. Generate it with `openssl rand -hex 32`.
- Placeholder defaults (for example `change_me`) exist only so a first local `docker compose up --build` succeeds; replace them in `.env`.
- Twilio/SMS settings are passed through unchanged from `.env`; dry-run remains the default. Docker does not add or alter SMS behaviour.
- The checked-in examples (`.env.example`, `config.example.h`, `secrets.example.h`, `deploy/oracle-cloud/env.production.example`) contain placeholders only.
- `firmware/esp32_suraksha_x/config.h` exists on this machine and is ignored; never upload or commit it. This folder is the Git repository for <https://github.com/kyashmitha12-blip/SURAKSHA-X> (`main`). If this folder was ever pushed or shared while `config.h` or `.env` was present, rotate the Wi-Fi password and any device, database or Twilio credentials. Review `git status` before any broad `git add` to confirm no secret is staged.
- `.gitignore` also excludes PEM/key/keystore files and local build output.

### Web dashboard data

The web dashboard only displays readings, risk assessments and alerts stored by the backend. It does not generate, replay or hard-code sensor values. Without an ESP32 connected, it shows an honest "no telemetry" / sensor-unavailable state. If you need test data, use the existing Simulation mode with the dashboard login (`POST /api/v1/simulation/mode?mode=SIMULATION` and the scenario endpoint); those records are labelled `SIMULATION`.

If the backend has a latest reading but the ESP32 has not reported for more than 15 seconds (or the backend marks it disconnected after its 10-second watchdog), the dashboard shows a **Telemetry is stale** banner with the last reading time and age. It keeps showing the last stored values rather than inventing new ones. Alerts and history failures are reported in their own sections while the snapshot/API status remains accurate.

To run only the web dashboard in dev mode against a backend on port 8080:

```powershell
cd suraksha-web-dashboard
npm install
npm run dev
```

Vite serves http://localhost:5173 and proxies `/api` to `http://localhost:8080`.

## Deployment options

### Railway Free + GitHub Pages (current public deployment)

Status: **deployed** on Railway Free with the dashboard on GitHub Pages. The dashboard is <https://kyashmitha12-blip.github.io/SURAKSHA-X/>; the backend is <https://backend-production-2bab67d7.up.railway.app>. The React dashboard is built for the Pages repository path, the Spring Boot backend and MySQL run on Railway, and MySQL stays on Railway's private network.

- Dashboard build: `VITE_BASE_PATH=/SURAKSHA-X/` and `VITE_API_BASE_URL=https://backend-production-2bab67d7.up.railway.app`; the local Docker dashboard still uses same-origin `/api`. No username, password or device token is placed in the Pages build.
- Dashboard access: public and read-only. The Pages site opens without a sign-in screen and loads status, readings, alerts and history from the Railway backend. Buzzer and other action controls are not shipped in the public build.
- Backend: honors Railway's injected `PORT`, allows CORS only from `https://kyashmitha12-blip.github.io`, and keeps the device-token filter on the ESP32 paths.
- Deploy workflow: [`.github/workflows/pages.yml`](.github/workflows/pages.yml) builds and deploys on pushes to `main`; repository variable `RAILWAY_API_URL` is set to the backend origin above.
- Free-plan limits: $5 usage/month, 0.5 GB RAM per service, 0.5 GB MySQL volume, services sleep when idle, and services stop when credit runs out. Continuous ESP32 telemetry keeps both services awake and is likely to exhaust the monthly credit; this is not an always-on service.
- Security: GET `/api/v1/safety/snapshot`, `/api/v1/safety/alerts`, `/api/v1/safety/risk-history`, `/api/v1/sensors/latest` and `/api/v1/sensors/history` are public read-only. All other `/api/**` routes (buzzer, acknowledgement, thresholds, simulation, serial, notifications) require `SURAKSHA_DASHBOARD_USER` / `SURAKSHA_DASHBOARD_PASSWORD`. CORS is still exact-origin, but it is not used as authentication. ESP32 telemetry and command polling remain separately protected by `X-Device-Token`.

See [`deploy/railway/README.md`](deploy/railway/README.md) for the exact Railway, Pages and ESP32 steps.

### Oracle Cloud Always Free

The current public deployment is Railway + GitHub Pages (above). An alternative production/cloud setup is prepared but **not deployed**, and it creates no cloud resources by itself. It runs the same web dashboard, backend and MySQL on a single Always Free Ampere instance behind Caddy HTTPS with admin authentication, with MySQL private to the instance. The ESP32 can send real telemetry to it over HTTPS using a separate device token.

The Oracle path is a genuinely free, stable VM option with an **Oracle Cloud Always Free instance plus a free DuckDNS subdomain**. The guide covers the VM, Caddy HTTPS, Basic-auth dashboard, private MySQL and device-token telemetry. It requires your Oracle account, a DuckDNS name and your action; no paid resources and no domain purchase are required. GitHub Pages cannot host Spring Boot or MySQL, and a Quick Tunnel is not a stable deployment.

See [`deploy/oracle-cloud/README.md`](deploy/oracle-cloud/README.md) for the Windows step-by-step guide, free-resource limits, security review and ESP32 token setup. The local `docker compose up` workflow above remains for development only.

### Deployment status

| Part | Status |
|---|---|
| GitHub source published | Yes — this repository |
| Railway backend + MySQL | Deployed — health endpoint returns `{"status":"UP"}` |
| GitHub Pages dashboard | Deployed — public read-only site at `https://kyashmitha12-blip.github.io/SURAKSHA-X/` |
| Oracle Cloud VM deployment | Not deployed — no VM is created or configured |
| Live ESP32 telemetry through a public backend | Not verified — needs the device token set on Railway and a flashed device |

The deployed system is only "live" when the Pages dashboard shows API ONLINE and either fresh readings or an honest "no telemetry" state sourced from the backend. A local `http://localhost:3000` dashboard, a repository link, or a temporary tunnel is not the public deployment.

### Optional GitHub Actions deployment (Oracle Cloud)

[`.github/workflows/deploy.yml`](.github/workflows/deploy.yml) can update an existing server on every push to `main`. It is **skipped by default** and only runs when the repository variable `DEPLOY_ENABLED` is `true` and these repository secrets exist:

- `DEPLOY_HOST` — the instance public IP or DNS name
- `DEPLOY_USER` — `ubuntu`
- `DEPLOY_SSH_KEY` — the private key that can log in to the instance
- `DEPLOY_KNOWN_HOSTS` — output of `ssh-keyscan -H <HOST>` (prevents host-key surprises)

The workflow uploads the project to `/opt/suraksha/app`, keeps the server's existing `.env`, and runs the production Compose stack. See [`deploy/oracle-cloud/README.md`](deploy/oracle-cloud/README.md) section 16 for the exact setup.

### Temporary sharing and Cloudflare Quick Tunnel limitation

A Cloudflare Quick Tunnel is a temporary URL for the laptop-hosted stack. The laptop, Docker Desktop and the tunnel must stay running, and the URL changes after a restart.

`config.yml` is not used by a Quick Tunnel; the "no config.yml" message is normal. To capture the URL, run with a log file and read the `https://*.trycloudflare.com` line:

```powershell
cloudflared tunnel --url http://localhost:3000 --allowed-mail <your-email> --logfile %TEMP%\suraksha-tunnel.log
```

**Known limitation:** an email-protected Quick Tunnel currently expires its authenticated session about 5 seconds after the PIN login (upstream cloudflared issue #1752). The HTML can load in the grace window, but the dashboard's polling `fetch` calls are then redirected to `login.trycloudflare.com`; the browser blocks the cross-origin redirect and the dashboard reports "Tunnel sign-in expired" / API OFFLINE. Directly opening an API URL once after login is not proof the dashboard works.

Workable choices:

1. **Oracle Cloud Always Free + DuckDNS** — recommended for a stable public URL; account and VM required, no paid resources.
2. **Named Cloudflare Tunnel + Cloudflare Access** on a domain you own — email OTP and a stable hostname; domain required.
3. **Tailscale Serve** — free and private; only devices in your tailnet can open it, and the viewer installs Tailscale.
4. **Plain Quick Tunnel + application-level password** — only if you accept that the tunnel URL itself is publicly reachable; this conflicts with the earlier "do not make the tunnel unrestricted" constraint.

## ESP32 USB Serial (Default)

1. Copy `firmware/esp32_suraksha_x/config.example.h` to `config.h` if it is missing (git ignores `config.h`), then open `firmware/esp32_suraksha_x/esp32_suraksha_x.ino` in Arduino IDE.
2. Install libraries: DHT sensor library, Adafruit Unified Sensor, Adafruit GFX, Adafruit SSD1306, ArduinoJson 7.
3. Select **ESP32 Dev Module**, your COM port, upload speed 921600, monitor 115200.
4. Upload, then close the Serial Monitor so the backend can open the port.
5. The sketch prints newline-terminated JSON telemetry and human-readable test lines. Only JSON lines are ingested.

Serial test commands: `E` / `F` / `C` buzzer patterns, `T` rotation demo, `X` stop test, `R` clear fall/test alert, `?` help.

## Wi-Fi Telemetry

### Local LAN mode (plain HTTP)

> **Current local state (verified 2026-12-08):** `firmware/esp32_suraksha_x/config.h` has `ENABLE_WIFI_MODE 0`, `BACKEND_HOST "192.168.1.100"`, `BACKEND_USE_HTTPS 0` and an empty `DEVICE_TOKEN`. The device ID is `SURAKSHA-X-ESP32`. The source will not send Wi-Fi telemetry until you set `ENABLE_WIFI_MODE 1`, set the correct host and reflash. The last stored `HARDWARE` readings in the backend are real, but they are not live.

1. Connect the laptop and ESP32 to the same hotspot or LAN. On the laptop run `ipconfig` and use the **IPv4 address of the adapter on that same network** (for example `192.168.1.23`). Never use `localhost` on the ESP32.
2. In `config.h` (or `secrets.h` if present) set `#define ENABLE_WIFI_MODE 1`, `#define BACKEND_HOST "<that IPv4>"`, `#define BACKEND_PORT 8080` and `#define BACKEND_USE_HTTPS 0`.
3. Allow inbound TCP 8080 on Windows Firewall for the Private profile, and make sure the hotspot does not enforce client isolation:
   ```powershell
   New-NetFirewallRule -DisplayName "SURAKSHA-X backend 8080" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow -Profile Private
   ```
4. Start Docker (or the Eclipse backend) and verify `http://localhost:8080/actuator/health` is `UP`.
5. Flash the sketch. The Serial Monitor should show the Wi-Fi connection and the backend should return HTTP 201. Telemetry posts to `http://<LAN-IP>:8080/api/v1/sensors/readings` with `deviceId` `SURAKSHA-X-ESP32`.
6. Keep PC and ESP32 on the same trusted network. Do **not** port-forward or expose the local HTTP backend to the internet. The local endpoint has no device token and is only safe on a trusted LAN.

If the laptop's IPv4 address changes, update `BACKEND_HOST` and reflash (or reserve a DHCP lease). If the hotspot isolates clients, USB serial or a router without client isolation is required.

### Cloud HTTPS mode (device token)

> The Railway backend is already deployed. Before flashing, confirm the device token is set on Railway (it is currently required before device routes accept traffic) and that `nslookup backend-production-2bab67d7.up.railway.app` resolves. The certificate hostname must match `BACKEND_HOST`; `https://<IP>` will fail certificate validation.

1. Set `ENABLE_WIFI_MODE 1` in `config.h`.
2. In `secrets.h`, set `BACKEND_USE_HTTPS 1`, `BACKEND_HOST` to the Railway hostname `backend-production-2bab67d7.up.railway.app` (no `https://`, no path), `BACKEND_PORT 443`, and `DEVICE_TOKEN` to the same value as the backend's `SURAKSHA_DEVICE_TOKEN`. Do not paste the token into any tracked file or chat. For Oracle, use your DNS name instead. The token must be at least 32 characters and must not start with `change_me` or `PASTE_`; the backend rejects short or placeholder tokens.
3. The firmware validates the public certificate chain using `cloud_root_ca.h`; it never calls `setInsecure()`. It also waits for NTP time because TLS checks certificate dates.
4. Telemetry posts to `https://<host>/api/v1/device/telemetry` with `X-Device-Token`. Buzzer commands poll the token-protected device command path. On Railway, the backend enforces the device token on those routes and leaves only read-only GETs public. On Oracle, Caddy additionally exempts only `/api/v1/device/telemetry` and `/api/v1/device/commands*` from Basic auth; the dashboard and all other endpoints stay behind the login.
5. See [`deploy/oracle-cloud/README.md`](deploy/oracle-cloud/README.md) Section 13 for the optional Oracle token setup and Windows flashing steps.

USB serial keeps working when Wi-Fi is enabled. If Wi-Fi drops, the firmware retries and continues USB telemetry.

## Buzzer Mute / Unmute

- The JavaFX dashboard buttons send `MUTE` / `UNMUTE` through the backend (this action needs the dashboard login). The public web dashboard is read-only and has no buzzer controls.
- USB mode: newline-terminated commands are written to the open serial port; telemetry confirms the applied state.
- Wi-Fi mode: the ESP32 polls `/api/v1/device/commands` and posts an acknowledgement to `/api/v1/device/commands/{id}/ack`. In cloud HTTPS mode those requests also carry the device token.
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
- **HARDWARE_WIFI**: local-network HTTP ingestion or authenticated HTTPS cloud ingestion from the ESP32.
- **SIMULATION**: isolated scenarios (`NORMAL`, `HEAT_WARNING`, `HIGH_HEAT_RISK`, `POTENTIAL_FALL`, `CONFIRMED_FALL`, `UNUSUAL_INACTIVITY`, `SENSOR_DISCONNECTED`, `MISSING_INVALID_DATA`). Simulation never sends SMS.

## Run in Eclipse

The JavaFX dashboard has its own run configuration and uses the backend dashboard login for its API calls. The public web dashboard does not require or send a login for reads. Docker runs the separate web dashboard only.

1. Import the parent Maven project (`pom.xml`) as an Existing Maven Project.
2. Use JDK 21 for both projects.
3. Backend: run `com.surakshax.backend.SurakshaBackendApplication` with environment variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (see `.env.example`). `SURAKSHA_DASHBOARD_USER` and `SURAKSHA_DASHBOARD_PASSWORD` are optional for public reads; set both to unlock operator actions. If only one is set, or the password is shorter than 12 characters or a `change_me` placeholder, startup fails. It listens on port 8080.
4. Dashboard: run `com.surakshax.dashboard.SurakshaDashboardApp` (JavaFX) with the same `SURAKSHA_DASHBOARD_USER` and `SURAKSHA_DASHBOARD_PASSWORD` environment variables, which it sends as HTTP Basic auth for API calls. If needed, add VM options:
   `--module-path <javafx-sdk>/lib --add-modules javafx.controls,javafx.fxml`
   or run `mvn -pl suraksha-dashboard javafx:run`.
5. Optional: set `SURAKSHA_BACKEND_URL=http://localhost:8080` if the backend uses another host/port.

## Safe Testing Without a Real SMS

1. Keep `SURAKSHA_NOTIFY_DRY_RUN=true` (the default). A confirmed hardware fall produces a `DRY_RUN` notification row and no message is sent.
2. Use Simulation -> `CONFIRMED_FALL` to see the dashboard fall state; simulation does not notify caregivers.
3. Use the firmware rotation demo (`T`) to verify the buzzer only; it never sends SMS.
4. Only after verifying the flow, set `DRY_RUN=false` with a test/verified recipient.

## GitHub, CI and Pages

- This folder is the Git repository for <https://github.com/kyashmitha12-blip/SURAKSHA-X>, branch `main`. Do not create a second repository.
- `.github/workflows/ci.yml` runs backend tests with the H2 test profile (no MySQL), the React production build, and `docker compose config --quiet`.
- `.github/workflows/pages.yml` builds the React dashboard with `VITE_BASE_PATH=/SURAKSHA-X/` and `VITE_API_BASE_URL=${{ vars.RAILWAY_API_URL }}`, then publishes it to GitHub Pages at <https://kyashmitha12-blip.github.io/SURAKSHA-X/>. It runs on every push to `main` (and by manual dispatch). The repository variable `RAILWAY_API_URL` is set to <https://backend-production-2bab67d7.up.railway.app>.
- Railway deploys the backend and MySQL from the same repository/branch, so a push to `main` updates both the Pages dashboard and the backend.
- `.gitignore` excludes `.env`, `firmware/esp32_suraksha_x/config.h`, `firmware/esp32_suraksha_x/secrets.h`, build output, `node_modules`, `dist`, and key/keystore files.
- Before any broad `git add`, run `git status` and confirm `config.h`, `secrets.h` and `.env` are not staged. Never commit dashboard passwords, Wi-Fi credentials or the device token.

```powershell
git status --short
git add README.md
git commit -m "Update README for the deployed setup"
git push origin main
```

## Quick troubleshooting

- **API OFFLINE at localhost:3000:** run `docker compose ps`, `docker compose logs backend`, and `curl.exe http://localhost:3000/api/v1/safety/snapshot`. Reads are public, so this should return JSON without credentials; a 401 here means the deployed backend still predates the public-read change. A 401 from an action route (buzzer, acknowledge, thresholds, simulation, serial) means the dashboard login is missing or wrong.
- **Port 8080 in use:** stop the Eclipse/JavaFX backend or the Docker backend; do not run both.
- **Telemetry stale:** check the ESP32 Serial Monitor, same hotspot/LAN, Windows Firewall TCP 8080 and `BACKEND_HOST`; the dashboard shows the last reading age.
- **Tunnel shows "Tunnel sign-in expired":** expected with `--allowed-mail` Quick Tunnels until upstream issue #1752 is fixed; use Oracle Always Free, a named tunnel with Access, or Tailscale Serve.
- **Public URL changed:** Quick Tunnel URLs are ephemeral. The stable public setup is the GitHub Pages dashboard + Railway backend above; a named tunnel or the Oracle VM are alternatives.

## Tests

```powershell
mvn -B -pl suraksha-backend -am verify
```

The backend tests use the H2 test profile in `suraksha-backend/src/test/resources/application.properties`; MySQL is not required. Verify the dashboard build separately:

```powershell
cd suraksha-web-dashboard
npm ci
npm run build
```
