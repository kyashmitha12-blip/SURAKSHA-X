# SURAKSHA-X on Railway Free + GitHub Pages

Status: **prepared, not deployed.** This guide uses only Railway's Free plan ($0, no payment method). It runs the Spring Boot backend and a private MySQL database on Railway and serves the React dashboard as a static GitHub Pages site.

> Railway's Free plan has hard limits. Read Section 1 before deploying. If a limit blocks you, stop; do not upgrade or add a card unless you choose to.

---

## 1. Railway Free plan limits (checked 2026-12-08)

From Railway's published Free plan:

- $5 of resource usage per month, no credit card. It does not roll over.
- 1 project with up to 3 services; each service up to **1 vCPU and 0.5 GB RAM**.
- Single-node MySQL is allowed, with one **0.5 GB volume**.
- Services and databases **sleep after 5–10 minutes without outbound traffic** and wake on the next request.
- When the $5 is used up, services stop until the next billing cycle.

Consequences for SURAKSHA-X:

- The backend is tuned to a 60% heap (`-XX:MaxRAMPercentage=60`) so it fits a 0.5 GB service. MySQL in 0.5 GB is tight but workable for this small dataset.
- A continuously transmitting ESP32 keeps the backend and MySQL awake around the clock. Two 0.5 GB services awake 24/7 will exceed $5/month and stop before month end. Dashboard usage that is intermittent is cheaper because idle services sleep.
- The database volume is only 0.5 GB. Current readings are small, but long-term history growth is limited.
- This is a demonstration deployment, not an always-on medical or safety service.

Railway docs: <https://docs.railway.com/pricing/free-plan>

---

## 2. Architecture

```
Browser
  │ HTTPS
  ▼
GitHub Pages (static React build, origin https://kyashmitha12-blip.github.io)
  │ CORS-allowed fetch to https://<backend>.up.railway.app/api/...
  ▼
Railway backend (Spring Boot, public HTTPS domain, X-Device-Token only on device paths)
  │ private Railway network
  ▼
Railway MySQL (no public domain, port not exposed)
  ▲
  │ HTTPS + X-Device-Token
ESP32 (BackendHost = <backend>.up.railway.app, port 443)
```

- MySQL stays private: **do not** add Public Access/TCP Proxy to the MySQL service.
- The backend has a public HTTPS domain for the browser and the ESP32. There is no separate database port.
- CORS allows exactly `https://kyashmitha12-blip.github.io`. It is not authentication; see Section 8.

---

## 3. Deploy MySQL and the backend on Railway

You must sign in with your own Railway account. This repository cannot create the account or accept Railway's terms for you.

1. Sign in at <https://railway.com> with GitHub. Do **not** add a payment method; stay on the Free/Trial plan.
2. Create a project and choose **Deploy MySQL**. Leave the service name `MySQL` (the variable references below use it).
3. Add a second service from **GitHub repo** `kyashmitha12-blip/SURAKSHA-X`, branch `main`.
4. In that backend service's settings:
   - **Root Directory:** leave as the repository root (`/`). Do not set it to `suraksha-backend`.
   - **Build → Dockerfile Path:** `suraksha-backend/Dockerfile`.
   - **Deploy → Healthcheck Path:** `/actuator/health`.
5. Add these **service variables** to the backend (Railway → Variables):

   | Variable | Value |
   |---|---|
   | `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
   | `DB_USERNAME` | `${{MySQL.MYSQLUSER}}` |
   | `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` |
   | `SURAKSHA_DEVICE_TOKEN` | a new secret, e.g. output of `openssl rand -hex 32` |
   | `SURAKSHA_CORS_ALLOWED_ORIGINS` | `https://kyashmitha12-blip.github.io` |
   | `SURAKSHA_SERIAL_AUTO_CONNECT` | `false` |
   | `SURAKSHA_NOTIFY_DRY_RUN` | `true` |

   `${{MySQL.*}}` references Railway's private MySQL service variables. If you renamed the database service, use its exact name instead of `MySQL`.

6. Deploy. In the backend service, **Settings → Networking → Generate Domain**. Copy the HTTPS origin, e.g. `https://suraksha-x-production.up.railway.app`.
7. Do **not** generate a domain or TCP proxy for MySQL.

The backend now respects Railway's injected `PORT`. Locally, Docker Compose still uses 8080.

---

## 4. Verify the Railway backend

With the backend domain:

```bash
# Health: expect {"status":"UP"}
curl -s https://<backend>.up.railway.app/actuator/health

# Dashboard read API: expect JSON
curl -s https://<backend>.up.railway.app/api/v1/safety/snapshot

# Device route without a token: expect HTTP 401
curl -i -X POST https://<backend>.up.railway.app/api/v1/device/telemetry \
  -H "Content-Type: application/json" -d "{}"

# Device command poll with the token: expect HTTP 200
curl -i -H "X-Device-Token: <token>" \
  "https://<backend>.up.railway.app/api/v1/device/commands?deviceId=SURAKSHA-X-ESP32"
```

Do not continue if health does not return `UP` or the database connection fails. Check Railway deploy logs for MySQL authentication or memory errors.

---

## 5. Deploy the dashboard to GitHub Pages

1. In the GitHub repository: **Settings → Pages → Build and deployment → Source: GitHub Actions**.
2. In **Settings → Secrets and variables → Actions → Variables**, add:
   - `RAILWAY_API_URL` = `https://<backend>.up.railway.app` (origin only, no trailing slash, no `/api`).
3. Run **Actions → Deploy dashboard to GitHub Pages → Run workflow**, or push to `main`.
4. The site is `https://kyashmitha12-blip.github.io/SURAKSHA-X/`.

The workflow builds with `VITE_BASE_PATH=/SURAKSHA-X/` and `VITE_API_BASE_URL=${{ vars.RAILWAY_API_URL }}`. For the Docker/nginx dashboard nothing changes: the API base stays empty and `/api` is same-origin.

If the workflow is skipped, `RAILWAY_API_URL` is missing. If the deploy step fails because Pages is not enabled, set the source to **GitHub Actions** as above and rerun.

---

## 6. Point the ESP32 at Railway

1. In `firmware/esp32_suraksha_x`, copy `secrets.example.h` to `secrets.h` (ignored by Git).
2. Set:
   ```cpp
   #define WIFI_SSID "your-wifi"
   #define WIFI_PASSWORD "your-wifi-password"

   #define BACKEND_USE_HTTPS 1
   #define BACKEND_HOST "your-service.up.railway.app"
   #define BACKEND_PORT 443
   #define DEVICE_TOKEN "the-same-value-as-SURAKSHA_DEVICE_TOKEN"
   ```
   - `BACKEND_HOST` is the Railway HTTPS hostname only: no `https://`, no path, no trailing slash.
   - `DEVICE_TOKEN` must be at least 32 characters and match the Railway variable. The backend rejects missing, short, or placeholder tokens.
3. In `config.h`, set `#define ENABLE_WIFI_MODE 1`.
4. Flash **ESP32 Dev Module** at 115200 monitor. With the device online you should see:
   ```
   WiFi: connected, IP ...
   HTTPS: clock synchronized for certificate validation.
   WiFi POST accepted (HTTP 201).
   ```
5. The dashboard should show new readings about once per second. If it shows stale telemetry, check the serial log, `BACKEND_HOST`, and the token.

Railway's certificate is publicly trusted; the firmware still validates it and waits for NTP. It never uses `setInsecure()`.

---

## 7. Free-plan operating notes

- The backend wakes on the first request after sleeping; the first dashboard load can take longer than 8 seconds while Railway starts it. Reload once after it wakes.
- While the dashboard is open it polls every 3 seconds, which keeps the backend awake; closing it lets the services sleep.
- When the monthly $5 is exhausted, Railway stops the services. Data on the 0.5 GB volume is kept. Do not add a card unless you decide to upgrade.
- Keep telemetry history small. The database volume is only 0.5 GB.

---

## 8. Security limitation (read)

Railway exposes the backend over public HTTPS. CORS only controls which browser origins may read responses; it does **not** authenticate callers. Anyone who knows the Railway URL can call the read endpoints and the dashboard buzzer endpoint with `curl`. Only `/api/v1/device/telemetry` and `/api/v1/device/commands*` require the device token.

Do not treat this setup as protected health data. If the data or buzzer control must be private, add authentication (for example an authenticated reverse proxy or application login) before using it with real people, or keep the Oracle Cloud Caddy Basic-auth deployment.

---

## 9. Troubleshooting

| Symptom | Check |
|---|---|
| Railway deploy fails | Dockerfile path is `suraksha-backend/Dockerfile` and Root Directory is the repo root. Health path is `/actuator/health`. |
| 502 from Railway | Deploy logs; the app must bind `$PORT`. This repo now does. |
| Backend starts then crashes | 0.5 GB RAM limit; check logs for OOM. Do not raise the plan unless you choose to. |
| `Access denied` / DB connection error | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` must reference the MySQL service; wait for MySQL to finish deploying. |
| Pages workflow skipped | Set repository variable `RAILWAY_API_URL`. |
| Pages shows 404 for assets | `VITE_BASE_PATH` must be `/SURAKSHA-X/` for this repository name. |
| Browser CORS error | `SURAKSHA_CORS_ALLOWED_ORIGINS` must be exactly `https://kyashmitha12-blip.github.io` (no path, no trailing slash). |
| Dashboard offline after idle | Railway woke the service slowly; reload once after it starts. |
| ESP32 `HTTP 401` | Token mismatch between `secrets.h` and Railway. Reflash after changing either. |
