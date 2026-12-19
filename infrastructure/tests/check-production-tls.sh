#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONFIG_FILE="$SCRIPT_DIR/../config/production.conf"

echo "========================================"
echo " Maschinenverleih – HTTPS-Prüfung"
echo "========================================"

if [[ ! -r "$CONFIG_FILE" ]]; then
    echo "FEHLER: Produktivkonfiguration fehlt."
    exit 1
fi

source "$CONFIG_FILE"

if ! command -v curl >/dev/null 2>&1; then
    echo "FEHLER: curl ist nicht installiert."
    exit 1
fi

URL="https://${PRODUCTION_DOMAIN}${HTTPS_CHECK_PATH}"

echo "Datum: $(date '+%d.%m.%Y %H:%M:%S')"
echo "Domain: $PRODUCTION_DOMAIN"
echo "Prüf-URL: $URL"

if ! RESULT=$(curl -q -sS \
    --max-time "$HTTPS_TIMEOUT" \
    --proto '=https' \
    -o /dev/null \
    -w '%{http_code} %{ssl_verify_result} %{time_total}' \
    "$URL"); then

    echo "FEHLER: HTTPS-Verbindung fehlgeschlagen."
    exit 1
fi

read -r HTTP_STATUS TLS_STATUS RESPONSE_TIME <<< "$RESULT"

echo "HTTP-Status: $HTTP_STATUS"
echo "TLS-Prüfung: $TLS_STATUS"
echo "Antwortzeit: $RESPONSE_TIME Sekunden"

if [[ "$TLS_STATUS" != "0" ]]; then
    echo "FEHLER: Zertifikatsprüfung fehlgeschlagen."
    exit 1
fi

echo "OK: TLS-Zertifikatsprüfung erfolgreich."

if [[ "$HTTP_STATUS" != "$HTTPS_EXPECTED_STATUS" ]]; then
    echo "FEHLER: Unerwarteter HTTP-Status."
    exit 1
fi

echo "OK: Erwarteter HTTP-Status erhalten."
echo "OK: HTTPS-Endpunkt erreichbar."

echo "========================================"
echo "GESAMTERGEBNIS: ERFOLGREICH"
echo "========================================"

exit 0
