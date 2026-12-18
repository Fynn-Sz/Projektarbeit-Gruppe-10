#!/usr/bin/env bash

set -euo pipefail

echo "=== Nginx-Installation starten ==="

# Systemvoraussetzungen prüfen
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
"$SCRIPT_DIR/01-system.sh"

# Paketlisten aktualisieren
apt-get update

# Nginx und curl installieren
apt-get install -y --no-remove nginx curl gettext-base

# Konfiguration überprüfen
nginx -t

# Dienst aktivieren und starten
systemctl enable --now nginx

# Dienststatus überprüfen
systemctl is-active --quiet nginx

# HTTP-Erreichbarkeit überprüfen
HTTP_STATUS=$(curl -sS --max-time 10 \
    -o /dev/null \
    -w '%{http_code}' \
    http://127.0.0.1/)

if [[ "$HTTP_STATUS" != "200" ]]; then
    echo "FEHLER: HTTP-Status $HTTP_STATUS"
    exit 1
fi

nginx -v

echo "OK: Nginx ist aktiv."
echo "OK: HTTP-Status $HTTP_STATUS"
echo "=== Nginx-Installation erfolgreich ==="
