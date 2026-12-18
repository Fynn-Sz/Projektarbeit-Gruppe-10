#!/usr/bin/env bash

set -euo pipefail

echo "=== HTTPS Reverse Proxy einrichten ==="

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
source "$SCRIPT_DIR/common.sh"

QUELLE="$PROJECT_DIR/config/maschinenverleih-https.conf"
ZIEL="/etc/nginx/sites-available/maschinenverleih-https"
LINK="/etc/nginx/sites-enabled/maschinenverleih-https"

# Zertifikate erstellen oder überprüfen
"$SCRIPT_DIR/06-https.sh"

# Nginx prüfen
systemctl is-active --quiet nginx

# Konfigurationsdatei prüfen
if [[ ! -f "$QUELLE" ]]; then
    echo "FEHLER: HTTPS-Konfiguration fehlt."
    exit 1
fi

# Unerwartete Zielpfade schützen
if [[ -L "$ZIEL" || -d "$ZIEL" ]]; then
    echo "FEHLER: Unerwarteter Zielpfad."
    exit 1
fi

if [[ -e "$LINK" || -L "$LINK" ]]; then
    if [[ ! -L "$LINK" || "$(readlink "$LINK")" != "$ZIEL" ]]; then
        echo "FEHLER: Bestehende Aktivierung prüfen."
        exit 1
    fi
fi

# Vorhandene Konfiguration sichern
BACKUP=$(mktemp -d)
trap 'rm -rf -- "$BACKUP"' EXIT

if [[ -f "$ZIEL" ]]; then
    cp -p "$ZIEL" "$BACKUP/konfiguration"
fi

NEUER_LINK=0

# HTTPS-Konfigurationsvorlage verarbeiten
envsubst '${DOMAIN} ${SERVER_IP} ${BACKEND_PORT} ${CERT_DIR}' \
    < "$QUELLE" > "$BACKUP/nginx-https.conf"

# Generierte Konfiguration installieren
install -m 0644 "$BACKUP/nginx-https.conf" "$ZIEL"

if [[ ! -L "$LINK" ]]; then
    ln -s "$ZIEL" "$LINK"
    NEUER_LINK=1
fi

# Konfiguration überprüfen
if ! nginx -t; then
    echo "FEHLER: HTTPS-Konfiguration ungültig."

    if [[ "$NEUER_LINK" == 1 ]]; then
        rm -- "$LINK"
    fi

    if [[ -f "$BACKUP/konfiguration" ]]; then
        cp -p "$BACKUP/konfiguration" "$ZIEL"
    else
        rm -- "$ZIEL"
    fi

    exit 1
fi

systemctl reload nginx

# HTTPS inklusive Zertifikatsprüfung testen
echo "Prüfe verschlüsselte Verbindung..."

for versuch in {1..5}; do

    if INHALT=$(curl -fsS --max-time 10 \
        --cacert "$CERT_DIR/ca.crt" \
        --resolve "$DOMAIN:443:127.0.0.1" \
        "https://$DOMAIN/") &&
        grep -Fq "Platzhalterdienst erreichbar" <<< "$INHALT"; then

        echo "OK: HTTPS-Verbindung erfolgreich."
        echo "OK: Zertifikatsprüfung erfolgreich."
        echo "OK: Reverse Proxy funktioniert."
        echo "OK: Platzhalterdienst erreichbar."

        exit 0
    fi

    sleep 1
done

echo "FEHLER: HTTPS-Funktionsprüfung fehlgeschlagen."
exit 1
