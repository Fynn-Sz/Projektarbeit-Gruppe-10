#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONFIG_FILE="$SCRIPT_DIR/../config/production.conf"

echo "========================================"
echo " Maschinenverleih – Zertifikatsprüfung"
echo "========================================"

if [[ ! -r "$CONFIG_FILE" ]]; then
    echo "UNBEKANNT: Konfiguration fehlt."
    exit 3
fi

source "$CONFIG_FILE"

if [[ "$(hostname)" != "$PRODUCTION_HOSTNAME" ]]; then
    echo "UNBEKANNT: Falsches Zielsystem."
    exit 3
fi

if [[ "$EUID" -ne 0 ]]; then
    echo "UNBEKANNT: Root-Rechte erforderlich."
    exit 3
fi

for cmd in openssl certbot nginx systemctl; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        echo "UNBEKANNT: $cmd fehlt."
        exit 3
    fi
done

CERT_FILE="${CERT_DIR}/${CERT_NAME}/fullchain.pem"

echo "Datum: $(date '+%d.%m.%Y %H:%M:%S')"
echo "Hostname: $(hostname)"
echo "Domain: $PRODUCTION_DOMAIN"

if [[ ! -r "$CERT_FILE" ]]; then
    echo "KRITISCH: Zertifikat nicht lesbar."
    exit 2
fi

if ! openssl x509 -in "$CERT_FILE" \
    -noout -subject -issuer -dates; then
    echo "KRITISCH: Zertifikat ungültig."
    exit 2
fi

STATUS=0

if ! openssl x509 -in "$CERT_FILE" \
    -noout -checkend "$((CERT_CRITICAL_DAYS * 86400))" \
    >/dev/null; then
    echo "KRITISCH: Zertifikat läuft innerhalb von $CERT_CRITICAL_DAYS Tagen ab oder ist abgelaufen."
    STATUS=2
elif ! openssl x509 -in "$CERT_FILE" \
    -noout -checkend "$((CERT_WARNING_DAYS * 86400))" \
    >/dev/null; then
    echo "WARNUNG: Zertifikat läuft innerhalb von $CERT_WARNING_DAYS Tagen ab."
    STATUS=1
else
    echo "OK: Zertifikat länger als $CERT_WARNING_DAYS Tage gültig."
fi

if systemctl is-active --quiet certbot.timer; then
    echo "OK: Certbot-Timer aktiv."
else
    echo "KRITISCH: Certbot-Timer inaktiv."
    STATUS=2
fi

if systemctl is-enabled --quiet certbot.timer; then
    echo "OK: Certbot-Autostart aktiviert."
else
    echo "KRITISCH: Certbot-Autostart deaktiviert."
    STATUS=2
fi

if systemctl is-active --quiet nginx; then
    echo "OK: Nginx aktiv."
else
    echo "KRITISCH: Nginx inaktiv."
    STATUS=2
fi

if nginx -t; then
    echo "OK: Nginx-Konfiguration gültig."
else
    echo "KRITISCH: Nginx-Konfiguration fehlerhaft."
    STATUS=2
fi

echo "========================================"

case "$STATUS" in
    0) echo "GESAMTERGEBNIS: ERFOLGREICH" ;;
    1) echo "GESAMTERGEBNIS: WARNUNG" ;;
    2) echo "GESAMTERGEBNIS: KRITISCH" ;;
esac

echo "========================================"

exit "$STATUS"
