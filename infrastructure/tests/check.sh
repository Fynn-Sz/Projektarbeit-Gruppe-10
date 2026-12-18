#!/usr/bin/env bash

set -uo pipefail

FEHLER=0
TEST_DIR="$(cd "$(dirname "$0")" && pwd)"

source "$TEST_DIR/../scripts/common.sh"

CA="$CERT_DIR/ca.crt"

if [[ $EUID -ne 0 ]]; then
    echo "FEHLER: Bitte mit sudo ausführen."
    exit 1
fi

echo "========================================"
echo " Maschinenverleih – Infrastrukturtest"
echo "========================================"

echo "Datum: $(date '+%d.%m.%Y %H:%M:%S')"
echo "Hostname: $(hostname)"

pruefen() {
    local beschreibung="$1"
    shift

    if "$@"; then
        echo "OK: $beschreibung"
    else
        echo "FEHLER: $beschreibung"
        FEHLER=$((FEHLER + 1))
    fi
}

# Docker überprüfen
pruefen "Docker aktiv" \
    systemctl is-active --quiet docker

pruefen "Docker Autostart" \
    systemctl is-enabled --quiet docker

docker_erreichbar() {
    docker info >/dev/null
}

pruefen "Docker Engine erreichbar" docker_erreichbar

pruefen "Docker Compose vorhanden" \
    docker compose version

# Nginx überprüfen
pruefen "Nginx aktiv" \
    systemctl is-active --quiet nginx

pruefen "Nginx Autostart" \
    systemctl is-enabled --quiet nginx

pruefen "Nginx-Konfiguration gültig" \
    nginx -t

# Container überprüfen
pruefen "Platzhaltercontainer läuft" \
    grep -qx true <<< "$(docker inspect \
    --format '{{.State.Running}}' \
    maschinenverleih-placeholder)"

# Backend überprüfen
pruefen "Backend erreichbar" \
    curl -fsS --max-time 10 \
   -o /dev/null "http://127.0.0.1:${BACKEND_PORT}/"

# HTTPS und Seiteninhalt überprüfen
if INHALT=$(curl -fsS --max-time 10 \
    --cacert "$CA" \
    --resolve "$DOMAIN:443:127.0.0.1" \
    "https://$DOMAIN/"); then

    echo "OK: HTTPS und Zertifikatsprüfung"

    pruefen "Korrekter Seiteninhalt" \
        grep -Fq "Platzhalterdienst erreichbar" \
        <<< "$INHALT"

else
    echo "FEHLER: HTTPS-Verbindung"
    FEHLER=$((FEHLER + 1))
fi

# Zertifikatslaufzeit prüfen
pruefen "Zertifikat mindestens 14 Tage gültig" \
    openssl x509 \
   -in "$CERT_DIR/server.crt" \
    -checkend 1209600 -noout

echo "========================================"
echo "Anzahl Fehler: $FEHLER"
echo "========================================"

if [[ "$FEHLER" -eq 0 ]]; then
    echo "GESAMTERGEBNIS: ERFOLGREICH"
    exit 0
else
    echo "GESAMTERGEBNIS: FEHLGESCHLAGEN"
    exit 1
fi
