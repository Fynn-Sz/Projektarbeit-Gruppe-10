#!/usr/bin/env bash

set -euo pipefail

echo "=== Platzhalterdienst bereitstellen ==="

# Projektverzeichnis bestimmen
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Zentrale Konfiguration laden
source "$SCRIPT_DIR/common.sh"

APP_DIR="$PROJECT_DIR/config/placeholder"

# Systemvoraussetzungen prüfen
"$SCRIPT_DIR/01-system.sh"

# Docker-Dienst überprüfen
if ! systemctl is-active --quiet docker; then
    echo "FEHLER: Docker ist nicht aktiv."
    exit 1
fi

# Benötigte Dateien überprüfen
if [[ ! -f "$APP_DIR/compose.yaml" ||
      ! -f "$APP_DIR/html/index.html" ]]; then
    echo "FEHLER: Konfigurationsdateien fehlen."
    exit 1
fi

# Compose-Konfiguration überprüfen
cd "$APP_DIR"

docker compose config --quiet

# Container bereitstellen
echo "Starte Platzhalterdienst..."
docker compose up -d

# Erreichbarkeit und Seiteninhalt prüfen
echo "Prüfe Backend auf Port $BACKEND_PORT..."

for versuch in {1..15}; do

    if INHALT=$(curl -fsS --max-time 5 \
        "http://127.0.0.1:${BACKEND_PORT}/") &&
        grep -Fq "Platzhalterdienst erreichbar" <<< "$INHALT"; then

        echo "OK: Platzhalterdienst erreichbar."
        echo "OK: Seiteninhalt erfolgreich geprüft."
        exit 0
    fi

    sleep 2
done

echo "FEHLER: Platzhalterdienst nicht erreichbar."

docker compose logs --tail 20
exit 1
