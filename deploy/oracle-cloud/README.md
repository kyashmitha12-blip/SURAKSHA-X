# SURAKSHA-X on Oracle Cloud Always Free

Status: **prepared, not deployed.** No Oracle Cloud resources were created, nothing was made public, and no paid or trial-credit resources are used by these files.

This guide deploys the **web dashboard**, **Spring Boot backend**, and a **private MySQL 8** database to one Oracle Cloud **Always Free** compute instance. The JavaFX dashboard is unchanged. The ESP32 can optionally send secure HTTPS telemetry using a separate device token.

> A local `docker compose up` is development, not deployment. This guide is for the public cloud instance only.

---

## 1. Cost and resource guardrails (read first)

- Use only resources the Oracle Cloud console labels **Always Free eligible**.
- Recommended shape: **VM.Standard.A1.Flex** (Ampere), **2 OCPU / 12 GB RAM** (the Always Free allowance is up to 4 OCPU / 24 GB). A 50 GB boot volume fits inside the 200 GB Always Free block-storage allowance.
- Do **not** select a paid shape, add a load balancer, use MySQL HeatWave, or upgrade the account.
- Do **not** rely on trial credits.
- The Always Free **VM.Standard.E2.1.Micro** (1 GB RAM) is not recommended for MySQL 8 + Spring Boot + Docker builds; it is likely to run out of memory.
- **Stop condition:** if Ampere A1 capacity is unavailable, stop. Do not substitute a paid shape. Retry later or try another availability domain in the home region.
- Do not add ingress rules for 8080, 3000 or 3306. Those ports must remain closed.

---

## 2. What is exposed

```
Internet
  │  TCP 80  (ACME + redirect to HTTPS)
  │  TCP 443 (HTTPS)
  ▼
Caddy  ────────────── public network (outbound for Let's Encrypt)
  │  edge network (internal)          │  device network (internal)
  ▼                                   ▼
web (nginx + React build)          device-only endpoints
  │  internal network               /api/v1/device/telemetry
  ▼                                 /api/v1/device/commands
backend (Spring Boot, port 8080 not published)
  ▼
mysql (MySQL 8, port 3306 not published)

ESP32 ── HTTPS 443 + X-Device-Token ── Caddy ── backend
SSH 22: only from your own public IP/32
```

- Only **80/443** and restricted **SSH** are reachable from the internet.
- The backend and MySQL have **no host ports**. They exist only on Docker internal networks.
- Caddy terminates TLS with a real Let's Encrypt certificate.
- The dashboard, `/api` and `/actuator` require the Caddy HTTP Basic authentication. In addition, the Spring Boot backend now requires its own dashboard login on every user-facing API route, including reads, alerts, simulations and buzzer control.
- Set `SURAKSHA_DASHBOARD_USER` / `SURAKSHA_DASHBOARD_PASSWORD` to the **same** username and plaintext password as the Caddy admin login. Caddy validates the browser's Authorization header first and forwards it to the backend, so mismatched values make `/api` return 401.
- Device telemetry and buzzer command polling are the only paths exempt from Basic auth. They are protected by a separate `X-Device-Token` checked in the backend.
- The dashboard is `https://<DOMAIN>/`; the backend API is the same HTTPS host under `https://<DOMAIN>/api/v1/...`. There is no separate public backend port.
- MySQL data lives in the `suraksha-x-prod_mysql-data` Docker volume, which survives container restarts, `docker compose down` (without `-v`), reboots, and instance stop/start. It does **not** survive deleting the instance; use the backup script.

---

## 3. Security review result (important)

The Spring Boot backend now has an application-level login on every dashboard and buzzer API route. This production stack layers it with network and edge controls:

- Caddy Basic auth over HTTPS protects the dashboard, `/api` and `/actuator` at the edge.
- The backend additionally validates `SURAKSHA_DASHBOARD_USER` / `SURAKSHA_DASHBOARD_PASSWORD` on user-facing `/api/**` routes. Set these to the same Caddy admin credentials; the browser will sign in to Caddy and then to the dashboard form.
- Backend and MySQL are private Docker networks with no published ports.
- SSH is restricted to your IP.
- Secrets live only in `/opt/suraksha/app/deploy/oracle-cloud/.env` (mode 600) and in the ESP32's ignored `secrets.h`.

**ESP32 cloud telemetry:** the firmware supports HTTPS with certificate validation against the public Let's Encrypt roots, plus a separate `X-Device-Token`. Caddy exposes only the telemetry and command-polling paths without Basic auth; the backend rejects those paths unless the token matches `SURAKSHA_DEVICE_TOKEN`. Dashboard login does not replace the device token. The device cannot access dashboard/read endpoints or actuator. Local plain-HTTP Wi-Fi mode remains available for a trusted LAN only; do not expose it to the internet.

No readings are fabricated. If the ESP32 is not connected or the token is wrong, the dashboard shows the honest no-telemetry/sensor state.

---

## 4. Prerequisites

- An Oracle Cloud account using Always Free resources.
- A domain name for HTTPS. If you do not own one, a free **DuckDNS** subdomain is ordinary DNS (not a tunnel) and works: create `suraksha-x.duckdns.org` and point it at the instance IP. If you use Cloudflare DNS, keep the record **DNS-only** (grey cloud), not proxied.
- An SSH key pair for the instance.
- Docker is not preinstalled; Step 6 installs it.
- Nothing from this repository needs to be committed or pushed.
- Do not substitute a temporary tunnel for this setup; the goal is a persistent HTTPS endpoint on your own DNS name.

---

## 5. Create the compute instance (Oracle Cloud Console)

1. Sign in to the Oracle Cloud Console in your **home region**.
2. **Compute → Instances → Create instance**.
3. Name: `suraksha-x-prod`.
4. Image: **Canonical Ubuntu 24.04** (or 22.04). Ubuntu images are free.
5. Shape: **Ampere → VM.Standard.A1.Flex**, **2 OCPU / 12 GB**.
   - Confirm the console shows **Always Free eligible**.
   - If capacity is unavailable, **stop here** and retry later; do not pick a paid shape.
6. Networking: create a new VCN with a **public subnet** and **assign a public IPv4 address**.
7. SSH keys: upload your public key (or let the console generate a key pair and download the private key).
8. Boot volume: **50 GB** (within Always Free).
9. Create the instance and note its **public IP address**.

### Open only the required ports

Edit the subnet's **Security List** (or NSG if you use one) and add ingress rules:

| Source | Protocol | Port | Purpose |
|---|---|---|---|
| Your public IP/32 | TCP | 22 | SSH administration |
| 0.0.0.0/0 | TCP | 80 | Let's Encrypt HTTP challenge + HTTPS redirect |
| 0.0.0.0/0 | TCP | 443 | Dashboard and API over HTTPS |

Remove/avoid any rules for 8080, 3000, 3306. Leave the default egress rule (all traffic) so Caddy can reach Let's Encrypt.

---

## 6. First SSH login and host firewall (Windows → server)

From PowerShell on Windows:

```powershell
# Optional: fix private-key permissions if SSH complains
icacls "$env:USERPROFILE\.ssh\oracle-suraksha.key" /inheritance:r
icacls "$env:USERPROFILE\.ssh\oracle-suraksha.key" /grant:r "$env:USERNAME:(R)"

ssh -i "$env:USERPROFILE\.ssh\oracle-suraksha.key" ubuntu@<PUBLIC_IP>
```

On the server, allow 80/443 through the host firewall (Oracle Ubuntu images have an iptables default that blocks them):

```bash
sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y iptables-persistent
sudo iptables -I INPUT -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT -p tcp --dport 443 -j ACCEPT
sudo netfilter-persistent save

# If ufw is active instead, also run:
sudo ufw status
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
```

Do not change or delete the SSH rule.

---

## 7. Install Docker Engine and Compose plugin

```bash
sudo apt-get install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo $VERSION_CODENAME) stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker ubuntu
```

Reconnect SSH (or run `newgrp docker`) so the `ubuntu` user can use Docker without sudo. Verify:

```bash
docker --version
docker compose version
```

---

## 8. Upload the project

Run in PowerShell on Windows:

```powershell
cd C:\Users\Yashmitha\OneDrive\SURAKSHA-X\extracted\YashSuraksha
tar -czf "$env:TEMP\suraksha-deploy.tar.gz" `
  --exclude=node_modules --exclude=target --exclude=dist `
  --exclude=logs --exclude=data --exclude=backups `
  --exclude=.env --exclude='*/.env' `
  --exclude=firmware/esp32_suraksha_x/config.h `
  --exclude=firmware/esp32_suraksha_x/secrets.h .
scp -i "$env:USERPROFILE\.ssh\oracle-suraksha.key" `
  "$env:TEMP\suraksha-deploy.tar.gz" ubuntu@<PUBLIC_IP>:/tmp/
```

On the server:

```bash
sudo mkdir -p /opt/suraksha/app
sudo chown -R ubuntu:ubuntu /opt/suraksha
tar -xzf /tmp/suraksha-deploy.tar.gz -C /opt/suraksha/app
rm /tmp/suraksha-deploy.tar.gz
ls /opt/suraksha/app/deploy/oracle-cloud
```

The archive intentionally excludes `.env`; create it on the server in the next step.

---

## 9. Point DNS at the instance

**DuckDNS (free, ordinary DNS):** sign in, create a subdomain, set its IP to `<PUBLIC_IP>`.
**Own domain:** add an `A` record such as `suraksha-x.example.com → <PUBLIC_IP>`.

Verify from Windows before starting Caddy:

```powershell
nslookup suraksha-x.example.com
```

It must return the instance public IP. If you stop/terminate the instance and the public IP changes, update DNS.

---

## 10. Create the server environment file

On the server:

```bash
cd /opt/suraksha/app/deploy/oracle-cloud
cp env.production.example .env
chmod 600 .env
```

Generate two database passwords and one device token:

```bash
openssl rand -hex 24
openssl rand -hex 24
openssl rand -hex 32
```

Generate the dashboard password hash (it prompts for the password, so the plaintext is not stored):

```bash
docker run --rm -it caddy:2.8.4-alpine caddy hash-password
```

Edit `.env`:

```bash
nano .env
```

Set at minimum:

- `DOMAIN` — the hostname from Step 9.
- `ACME_EMAIL` — your email for Let's Encrypt.
- `ADMIN_USER` — a non-default admin name.
- `ADMIN_PASSWORD_HASH` — the bcrypt hash, wrapped in **single quotes** (it contains `$`).
- `SURAKSHA_DASHBOARD_USER` and `SURAKSHA_DASHBOARD_PASSWORD` — the same username and plaintext password you used for Caddy above. The backend requires this second application login.
- `MYSQL_APP_PASSWORD` and `MYSQL_ROOT_PASSWORD` — the generated passwords.
- `SURAKSHA_DEVICE_TOKEN` — the 32-byte hex token from the third command. Copy the same value into the ESP32 `secrets.h` later. The backend rejects device paths when this is empty.
- Leave `SURAKSHA_NOTIFY_DRY_RUN=true` unless you deliberately change SMS behaviour. SMS code is untouched.

> MySQL reads these passwords only on first initialization of an empty data volume. Set them correctly now. Changing them later in `.env` requires an SQL password change or recreating the volume.

Keep `.env` mode 600 and never commit or upload it to GitHub.

---

## 11. Start the production stack

```bash
cd /opt/suraksha/app/deploy/oracle-cloud
docker compose --env-file .env -f docker-compose.prod.yml up -d --build
docker compose --env-file .env -f docker-compose.prod.yml ps
```

Watch Caddy obtain the certificate:

```bash
docker compose --env-file .env -f docker-compose.prod.yml logs -f caddy
```

Wait for a successful certificate message, then press `Ctrl+C`. Do not repeatedly restart Caddy while DNS is wrong; Let's Encrypt has rate limits.

The first build takes several minutes on the instance (Maven + npm downloads).

---

## 12. Verify the deployment

From Windows:

```powershell
# 401 without credentials is expected
curl.exe -I https://suraksha-x.example.com/

# 200 with the dashboard credentials
curl.exe -u "admin:YOUR_DASHBOARD_PASSWORD" https://suraksha-x.example.com/actuator/health
curl.exe -u "admin:YOUR_DASHBOARD_PASSWORD" https://suraksha-x.example.com/api/v1/safety/snapshot

# Device telemetry without the device token must be 401
curl.exe -i -X POST https://suraksha-x.example.com/api/v1/device/telemetry `
  -H "Content-Type: application/json" -d "{}"

# These must all be False (ports not exposed)
Test-NetConnection <PUBLIC_IP> -Port 8080
Test-NetConnection <PUBLIC_IP> -Port 3000
Test-NetConnection <PUBLIC_IP> -Port 3306
```

Open `https://suraksha-x.example.com/` in a browser. The browser prompts for the Caddy Basic-auth username/password, then the dashboard shows its own sign-in form. Enter the same dashboard username/password; the backend rejects anonymous or mismatched API requests.

On the server, `./verify.sh` performs the unauthenticated 401 checks and prints the TLS certificate dates.

Reboot persistence test:

```bash
sudo reboot
# reconnect, then:
cd /opt/suraksha/app/deploy/oracle-cloud
docker compose --env-file .env -f docker-compose.prod.yml ps
```

All services should return healthy and MySQL data should remain.

---

## 13. Connect the ESP32 over HTTPS (Windows)

Cloud telemetry starts only after the device is flashed with the same token as the server. The ESP32 validates the public Let's Encrypt certificate chain; there is no `setInsecure()` fallback. Caddy is pinned to Let's Encrypt in the `Caddyfile` so these trust anchors match.

### 13.1 Put the token on the server

If `SURAKSHA_DEVICE_TOKEN` was not already set in Step 10:

```bash
cd /opt/suraksha/app/deploy/oracle-cloud
openssl rand -hex 32
nano .env
# add: SURAKSHA_DEVICE_TOKEN=<the generated value>
docker compose --env-file .env -f docker-compose.prod.yml up -d backend
```

Keep that value secret. It is separate from the dashboard Basic-auth password.

### 13.2 Configure the ESP32

1. In Windows, copy the example secret file:
   ```powershell
   cd C:\Users\Yashmitha\OneDrive\SURAKSHA-X\extracted\YashSuraksha\firmware\esp32_suraksha_x
   copy secrets.example.h secrets.h
   notepad secrets.h
   ```
2. Replace the placeholders. Comment out the local block and uncomment/enter the cloud block:
   ```cpp
   #define WIFI_SSID "your-wifi"
   #define WIFI_PASSWORD "your-wifi-password"

   // Comment out the local block in secrets.example.h.
   // Cloud HTTPS block:
   #define BACKEND_USE_HTTPS 1
   #define BACKEND_HOST "suraksha-x.duckdns.org"
   #define BACKEND_PORT 443
   #define DEVICE_TOKEN "paste_same_value_as_SURAKSHA_DEVICE_TOKEN"
   ```
   - `BACKEND_HOST` must be the DNS name on the certificate, **not** an IP and **not** include `https://` or a trailing slash.
   - Leave the local block commented so the definitions are not duplicated.
3. In `config.h`, set:
   ```cpp
   #define ENABLE_WIFI_MODE 1
   ```
4. `secrets.h` and `config.h` are ignored by git. Never commit them.

### 13.3 Flash and watch the serial monitor

1. Open `esp32_suraksha_x.ino` in Arduino IDE.
2. Board: **ESP32 Dev Module**. Port: your COM port. Upload speed 921600, monitor 115200.
3. Install the same libraries as the USB build: DHT sensor library, Adafruit Unified Sensor, Adafruit GFX, Adafruit SSD1306, ArduinoJson 7.
4. Upload, then open Serial Monitor at 115200.
5. Expected first lines once Wi-Fi and time are ready:
   ```
   WiFi: connected, IP ...
   HTTPS: clock synchronized for certificate validation.
   WiFi POST accepted (HTTP 201).
   ```

NTP is required because TLS checks certificate dates. If you see `HTTPS: waiting for NTP clock`, let the device reach the internet on UDP 123 or check Wi-Fi/DNS. It will not send until the clock is valid.

### 13.4 Verify real readings

1. Log in to `https://<DOMAIN>/` with the dashboard username/password.
2. New temperature, humidity, acceleration and risk readings should appear about once per second. They are the actual ESP32 values, not simulation.
3. The dashboard's MUTE/UNMUTE buttons use the token-protected command poll. The device checks about every 2 seconds; the command is CONFIRMED when telemetry reports the new state.
4. From Windows, confirm the device route cannot be used without the token:
   ```powershell
   curl.exe -i -X POST https://suraksha-x.example.com/api/v1/device/telemetry `
     -H "Content-Type: application/json" -d "{}"
   ```
   Expect `401 Unauthorized`.

### 13.5 Rotate the token later

Change `SURAKSHA_DEVICE_TOKEN` in the server `.env`, recreate the backend, update `DEVICE_TOKEN` in `secrets.h`, and reflash. The old token stops working immediately after the backend restarts.

---

## 14. Operations

**Logs**

```bash
docker compose --env-file .env -f docker-compose.prod.yml logs -f backend
docker compose --env-file .env -f docker-compose.prod.yml logs -f caddy
```

**Restart / stop (keeps data)**

```bash
docker compose --env-file .env -f docker-compose.prod.yml restart
docker compose --env-file .env -f docker-compose.prod.yml down
```

Never use `down -v` unless you intend to delete the MySQL volume.

**Update the application**

Upload a new archive (Step 8), extract over `/opt/suraksha/app` (do not overwrite `.env`), then:

```bash
cd /opt/suraksha/app/deploy/oracle-cloud
docker compose --env-file .env -f docker-compose.prod.yml up -d --build
```

**Backup and restore**

```bash
chmod +x backup.sh restore.sh verify.sh
./backup.sh
```

Schedule daily backups and copy them off the instance:

```bash
crontab -e
# add:
0 2 * * * /opt/suraksha/app/deploy/oracle-cloud/backup.sh >> /opt/suraksha/app/deploy/oracle-cloud/backup.log 2>&1
```

Restore (services are stopped/restarted by the script):

```bash
./restore.sh backups/suraksha-YYYYMMDDTHHMMSSZ.sql.gz
```

**MySQL administration**

No MySQL port is published. Use the container:

```bash
docker compose --env-file .env -f docker-compose.prod.yml exec mysql bash
mysql -uroot -p
```

---

## 15. Troubleshooting

| Symptom | Check |
|---|---|
| Certificate not issued | DNS returns the instance IP; ingress 80/443 open in the security list **and** host firewall; wait and check Caddy logs once, do not restart in a loop |
| `502` from Caddy | `docker compose ... ps`; backend must be healthy; check backend logs |
| `401` in browser | Wrong Caddy or backend dashboard username/password. `SURAKSHA_DASHBOARD_USER/PASSWORD` must match `ADMIN_USER` and the password used to generate `ADMIN_PASSWORD_HASH`; recreate Caddy after changing the hash and recreate the backend after changing its login. |
| Backend cannot connect to MySQL | Passwords in `.env` must match the values used when the MySQL volume was first created |
| Dashboard shows no live readings | ESP32 powered/flashed with `ENABLE_WIFI_MODE 1` and the cloud block; `BACKEND_HOST` matches the certificate name exactly; `DEVICE_TOKEN` matches `SURAKSHA_DEVICE_TOKEN`; check serial for NTP and HTTP status |
| Serial shows `WiFi POST HTTP 401` | Token mismatch: update `secrets.h`, reflash, and confirm the backend was recreated with the new env value |
| Serial shows TLS/certificate errors | Clock not synchronized (NTP), wrong hostname, or a certificate not issued by Let's Encrypt; do not switch to insecure TLS |
| Serial shows `WiFi POST HTTP 502` | Caddy cannot reach the backend or the backend is unhealthy; check `docker compose ps` and backend logs |
| Port 8080/3000/3306 answers | Remove the security-list rule and check `docker compose ps` — no host ports are declared |

---

## 16. Optional: deploy from GitHub Actions

The workflow at `.github/workflows/deploy.yml` is present but **skipped by default**. It uploads the repository to `/opt/suraksha/app` and rebuilds the production stack; it never uploads `.env`, backups, `config.h`, or `secrets.h`.

Enable it only after the instance exists and the manual deployment in Section 11 has worked once:

1. In GitHub, open **Settings → Secrets and variables → Actions**.
2. Add these **repository secrets**:
   - `DEPLOY_HOST` — instance public IP or DNS name
   - `DEPLOY_USER` — `ubuntu`
   - `DEPLOY_SSH_KEY` — the full private key text used for the instance
   - `DEPLOY_KNOWN_HOSTS` — output of `ssh-keyscan -H <HOST>` (run it in WSL or any Linux shell)
3. Add the **repository variable** `DEPLOY_ENABLED` with value `true`.
4. Push to `main`, or run **Actions → Deploy production (Oracle Cloud) → Run workflow**.

If the variable is absent or any secret is missing, the deploy job is skipped. The instance must already have Docker installed (Sections 6–7) and a valid `deploy/oracle-cloud/.env` (Section 10), because the workflow does not create them.

## 17. What still needs your action in the cloud console

1. Sign in to Oracle Cloud and create the Always Free A1 instance (Section 5), including the VCN/security list.
2. Create/point the DNS record at the instance public IP (Section 9).
3. SSH in with your private key and run the server-side steps.
4. Choose the dashboard admin password locally and generate its bcrypt hash on the server.
5. Generate `SURAKSHA_DEVICE_TOKEN`, put it in the server `.env`, and flash the same value into the ESP32 `secrets.h`.
6. Approve the final `up` step that makes the dashboard publicly reachable.

If any Always Free resource is unavailable or insufficient, stop and report it. Do not substitute a paid resource.
