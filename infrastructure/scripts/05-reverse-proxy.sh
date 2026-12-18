#!/usr/bin/env bash

set -euo pipefail

echo "=== Reverse Proxy einrichten ==="

# Projektverzeichnisse ermitteln
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
source "$SCRIPT_DIR/common.sh"

QUELLE="$PROJECT_DIR/config/maschinenverleih.conf"
ZIEL="/etc/nginx/sites-available/maschinenverleih"
LINK="/etc/nginx/sites-enabled/maschinenverleih"

# Systemvoraussetzungen prüfen
"$SCRIPT_DIR/01-system.sh"

# Konfigurationsdatei prüfen
if [[ ! -f "$QUELLE" ]]; then
    echo "FEHLER: Nginx-Konfiguration fehlt."
    exit 1
fi

# Nginx-Dienst prüfen
systemctl is-active --quiet nginx

# Platzhalterdienst überprüfen
echo "Prüfe Backend..."

INHALT=$(curl -fsS --max-time 10 \
    "http://127.0.0.1:${BACKEND_PORT}/")

if ! grep -Fq "Platzhalterdienst erreichbar" <<< "$INHALT"; then
    echo "FEHLER: Backend liefert falschen Inhalt."
    exit 1
fi

echo "OK: Backend erreichbar."

# Unerwartete vorhandene Dateien schützen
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

# Vorhandene Konfiguration zwischensichern
BACKUP=$(mktemp -d)
trap 'rm -rf -- "$BACKUP"' EXIT

if [[ -f "$ZIEL" ]]; then
    cp -p "$ZIEL" "$BACKUP/konfiguration"
fi

NEUER_LINK=0

# Konfigurationsvorlage verarbeiten
envsubst '${DOMAIN} ${SERVER_IP} ${BACKEND_PORT}' \
    < "$QUELLE" > "$BACKUP/nginx.conf"

# Generierte Konfiguration installieren
install -m 0644 "$BACKUP/nginx.conf" "$ZIEL"

# Konfiguration aktivieren
if [[ ! -L "$LINK" ]]; then
    ln -s "$ZIEL" "$LINK"
    NEUER_LINK=1
fi

# Syntaxprüfung und Rücksicherung im Fehlerfall
if ! nginx -t; then
    echo "FEHLER: Ungültige Nginx-Konfiguration."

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

# Konfiguration neu laden
systemctl reload nginx

# Reverse Proxy testen
echo "Prüfe Reverse Proxy..."

for versuch in {1..5}; do
    if INHALT=$(curl -fsS --max-time 5 \
       -H "Host: $DOMAIN" \
        http://127.0.0.1/) &&
        grep -Fq "Platzhalterdienst erreichbar" <<< "$INHALT"; then

        echo "OK: Reverse Proxy funktioniert."
        echo "OK: Seiteninhalt erfolgreich geprüft."
        exit 0
    fi

    sleep 1
done

echo "FEHLER: Reverse Proxy nicht erreichbar."
exit 1
