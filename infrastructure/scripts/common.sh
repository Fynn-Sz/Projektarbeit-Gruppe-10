#!/usr/bin/env bash

# Gemeinsame Funktionen und Konfiguration
# Maschinenverleih – Gruppe 10

COMMON_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(dirname "$COMMON_DIR")"
SETTINGS="$PROJECT_DIR/config/settings.conf"

# Konfigurationsdatei überprüfen
if [[ ! -f "$SETTINGS" ]]; then
    echo "FEHLER: Konfigurationsdatei fehlt."
    exit 1
fi

# Vertrauenswürdige Projektkonfiguration laden
source "$SETTINGS"

# Testumgebung überprüfen
if [[ "$(hostname)" != "maschinenverleih-test" ]]; then
    echo "FEHLER: Nur auf dem Testserver erlaubt."
    exit 1
fi

# IP-Adresse automatisch ermitteln
if [[ -z "${SERVER_IP:-}" ]]; then

    SERVER_IP=$(ip -4 route get 1.1.1.1 |
        awk '{
            for(i=1;i<=NF;i++)
                if($i=="src") {
                    print $(i+1)
                    exit
                }
        }')

fi

# IPv4-Adresse überprüfen
if ! python3 -c \
    'import ipaddress,sys; ipaddress.IPv4Address(sys.argv[1])' \
    "$SERVER_IP" 2>/dev/null; then

    echo "FEHLER: Ungültige IPv4-Adresse."
    exit 1
fi

# Domain überprüfen
if [[ ! "$DOMAIN" =~ ^[a-zA-Z0-9.-]+$ ]]; then
    echo "FEHLER: Ungültige Domain."
    exit 1
fi

# Backend-Port überprüfen
if [[ ! "$BACKEND_PORT" =~ ^[1-9][0-9]{0,4}$ ]] ||
   (( BACKEND_PORT > 65535 )); then

    echo "FEHLER: Ungültiger Backend-Port."
    exit 1
fi

# Zertifikatsverzeichnis überprüfen
if [[ ! "$CERT_DIR" =~ ^/etc/maschinenverleih/[a-zA-Z0-9_-]+$ ]]; then
    echo "FEHLER: Ungültiges Zertifikatsverzeichnis."
    exit 1
fi

# Zertifikatslaufzeiten überprüfen
if [[ ! "$CA_VALIDITY" =~ ^[1-9][0-9]{0,3}$ ||
      ! "$CERT_VALIDITY" =~ ^[1-9][0-9]{0,3}$ ]] ||
   (( CERT_VALIDITY > CA_VALIDITY )); then

    echo "FEHLER: Ungültige Zertifikatslaufzeiten."
    exit 1
fi

# Variablen für untergeordnete Prozesse bereitstellen
export DOMAIN SERVER_IP BACKEND_PORT CERT_DIR
export CA_VALIDITY CERT_VALIDITY

# Konfiguration anzeigen
show_config() {
    echo "=== Infrastrukturkonfiguration ==="
    echo "Domain: $DOMAIN"
    echo "Server-IP: $SERVER_IP"
    echo "Backend-Port: $BACKEND_PORT"
    echo "Zertifikatspfad: $CERT_DIR"
    echo "CA-Gültigkeit: $CA_VALIDITY Tage"
    echo "Zertifikatsgültigkeit: $CERT_VALIDITY Tage"
}
