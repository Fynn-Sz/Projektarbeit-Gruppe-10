#!/usr/bin/env bash

set -euo pipefail

echo "=== Systemvoraussetzungen prüfen ==="

# Root-Berechtigungen prüfen
if [[ $EUID -ne 0 ]]; then
    echo "FEHLER: Root-Berechtigungen erforderlich."
    exit 1
fi

# Betriebssystem überprüfen
source /etc/os-release

if [[ "$ID" != "ubuntu" || "$VERSION_ID" != "24.04" ]]; then
    echo "FEHLER: Ubuntu Server 24.04 erforderlich."
    exit 1
fi

echo "OK: $PRETTY_NAME"

# Prozessorarchitektur überprüfen
ARCH=$(dpkg --print-architecture)

case "$ARCH" in
    amd64|arm64)
        echo "OK: Architektur $ARCH wird unterstützt."
        ;;
    *)
        echo "FEHLER: Architektur nicht unterstützt."
        exit 1
        ;;
esac

# Hostname ausgeben
echo "Hostname: $(hostname)"

# Speicherplatz anzeigen
echo "Verfügbarer Speicherplatz:"
df -h /

echo "=== Systemprüfung erfolgreich ==="
