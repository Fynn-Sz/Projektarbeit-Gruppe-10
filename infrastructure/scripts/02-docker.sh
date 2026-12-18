#!/usr/bin/env bash

set -euo pipefail

echo "=== Docker-Installation starten ==="

# Systemvoraussetzungen prüfen
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
"$SCRIPT_DIR/01-system.sh"

# Betriebssysteminformationen laden
source /etc/os-release
ARCH=$(dpkg --print-architecture)

# Abhängigkeiten installieren
echo "Installiere Voraussetzungen..."

apt-get update
apt-get install -y --no-remove ca-certificates curl

# Verzeichnis für Signaturschlüssel erstellen
install -m 0755 -d /etc/apt/keyrings

# Offiziellen Docker-Schlüssel herunterladen
echo "Docker-Signaturschlüssel herunterladen..."

TEMP_KEY=$(mktemp)
trap 'rm -f "$TEMP_KEY"' EXIT

curl -fsSL https://download.docker.com/linux/ubuntu/gpg \
    -o "$TEMP_KEY"

install -m 0644 "$TEMP_KEY" /etc/apt/keyrings/docker.asc

# Docker-Paketquelle einrichten
echo "Docker-Paketquelle konfigurieren..."

cat > /etc/apt/sources.list.d/docker.sources <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: ${UBUNTU_CODENAME:-$VERSION_CODENAME}
Components: stable
Architectures: $ARCH
Signed-By: /etc/apt/keyrings/docker.asc
EOF

# Paketlisten aktualisieren
apt-get update

# Docker installieren
echo "Installiere Docker und Docker Compose..."

apt-get install -y --no-remove \
    docker-ce \
    docker-ce-cli \
    containerd.io \
    docker-buildx-plugin \
    docker-compose-plugin

# Docker aktivieren und starten
systemctl enable --now docker

# Funktion überprüfen
echo "=== Docker-Funktionsprüfung ==="

systemctl is-active --quiet docker
docker version --format '{{.Server.Version}}'
docker compose version
docker info > /dev/null

echo "OK: Docker wurde erfolgreich eingerichtet."
