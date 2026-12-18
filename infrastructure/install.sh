#!/usr/bin/env bash

set -euo pipefail

# Grundeinstellungen
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SCRIPT_DIR="$PROJECT_DIR/scripts"

STARTZEIT=$(date +%s)

echo "========================================"
echo " Maschinenverleih – Gruppe 10"
echo " Automatisierte Serverinstallation"
echo "========================================"

# Root-Berechtigungen prüfen
if [[ $EUID -ne 0 ]]; then
    echo "FEHLER: Bitte mit sudo ausführen."
    exit 1
fi

# Schutz des Produktivservers
if [[ "$(hostname)" != "maschinenverleih-test" ]]; then
    echo "FEHLER: Nur auf dem Testserver erlaubt."
    exit 1
fi

# Gemeinsame Konfiguration überprüfen
if [[ ! -r "$SCRIPT_DIR/common.sh" ]]; then
    echo "FEHLER: common.sh fehlt."
    exit 1
fi

if [[ ! -r "$PROJECT_DIR/config/settings.conf" ]]; then
    echo "FEHLER: settings.conf fehlt."
    exit 1
fi

# Syntax überprüfen
bash -n "$SCRIPT_DIR/common.sh"
bash -n "$PROJECT_DIR/config/settings.conf"

# Zentrale Konfiguration laden
source "$SCRIPT_DIR/common.sh"

# Aktuelle Einstellungen anzeigen
show_config

# Installationsreihenfolge festlegen
SKRIPTE=(
    "01-system.sh"
    "02-docker.sh"
    "03-nginx.sh"
    "04-placeholder.sh"
    "05-reverse-proxy.sh"
    "07-https-proxy.sh"
)

# 06-https.sh wird durch 07-https-proxy.sh aufgerufen

# Alle benötigten Skripte vorab prüfen
for skript in "${SKRIPTE[@]}" "06-https.sh"; do

    if [[ ! -x "$SCRIPT_DIR/$skript" ]]; then
        echo "FEHLER: $skript fehlt oder ist nicht ausführbar."
        exit 1
    fi

    bash -n "$SCRIPT_DIR/$skript"
done

echo "OK: Alle Installationsskripte vorhanden."

# Installationsskripte ausführen
for skript in "${SKRIPTE[@]}"; do

    echo ""
    echo "----------------------------------------"
    echo "Starte $skript"
    echo "----------------------------------------"

    if "$SCRIPT_DIR/$skript"; then
        echo "OK: $skript erfolgreich abgeschlossen."
    else
        STATUS=$?
        echo "FEHLER: $skript fehlgeschlagen."
        echo "Statuscode: $STATUS"
        exit "$STATUS"
    fi

done

# Abschlussbericht
ENDZEIT=$(date +%s)

# Automatischen Infrastrukturtest durchführen
echo ""
echo "=== Automatischer Abschlusstest ==="

if [[ ! -x "$PROJECT_DIR/tests/check.sh" ]]; then
    echo "FEHLER: Prüfskript fehlt."
    exit 1
fi

if "$PROJECT_DIR/tests/check.sh"; then
    echo "OK: Infrastrukturtest bestanden."
else
    echo "FEHLER: Infrastrukturtest fehlgeschlagen."
    exit 1
fi

DAUER=$((ENDZEIT - STARTZEIT))

echo ""
echo "========================================"
echo " Installation erfolgreich abgeschlossen"
echo "========================================"

echo "Hostname: $(hostname)"
echo "Architektur: $(dpkg --print-architecture)"
echo "Datum: $(date '+%d.%m.%Y %H:%M:%S')"
echo "Installationsdauer: $DAUER Sekunden"

echo ""
echo "Docker:"
docker version --format '{{.Server.Version}}'

echo "Docker Compose:"
docker compose version

echo "Nginx:"
nginx -v

echo ""
echo "=== Installation beendet ==="
