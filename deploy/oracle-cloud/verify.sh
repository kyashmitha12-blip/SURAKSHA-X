#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

set -a
# shellcheck disable=SC1091
source ./.env
set +a

echo "Dashboard without credentials (expect 401):"
curl -s -o /dev/null -w '  HTTP %{http_code}\n' "https://${DOMAIN}/"

echo "API without credentials (expect 401):"
curl -s -o /dev/null -w '  HTTP %{http_code}\n' "https://${DOMAIN}/api/v1/safety/snapshot"

echo "Device telemetry without token (expect 401):"
curl -s -o /dev/null -w '  HTTP %{http_code}\n' -X POST "https://${DOMAIN}/api/v1/device/telemetry" \
  -H 'Content-Type: application/json' -d '{}'

echo "Device command poll with token (expect 200):"
curl -s -o /dev/null -w '  HTTP %{http_code}\n' \
  -H "X-Device-Token: ${SURAKSHA_DEVICE_TOKEN}" \
  "https://${DOMAIN}/api/v1/device/commands?deviceId=SURAKSHA-X-ESP32"

echo "TLS certificate:"
echo | openssl s_client -connect "${DOMAIN}:443" -servername "${DOMAIN}" 2>/dev/null \
  | openssl x509 -noout -subject -issuer -dates

echo
echo "From Windows, also verify these must FAIL (TcpTestSucceeded: False):"
echo "  Test-NetConnection <PUBLIC_IP> -Port 8080"
echo "  Test-NetConnection <PUBLIC_IP> -Port 3000"
echo "  Test-NetConnection <PUBLIC_IP> -Port 3306"
