#!/usr/bin/env bash

set -euo pipefail

umask 077

echo "=== TLS-Zertifikate einrichten ==="

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Zentrale Konfiguration laden
source "$SCRIPT_DIR/common.sh"

# Systemvoraussetzungen prüfen
"$SCRIPT_DIR/01-system.sh"

# Zertifikatsverzeichnis erstellen
install -d -m 0700 "$CERT_DIR"
cd "$CERT_DIR"

# Lokale Zertifizierungsstelle erstellen
if [[ ! -e ca.key && ! -e ca.crt ]]; then

    echo "Erstelle lokale Test-CA..."

    openssl req -x509 -newkey rsa:4096 \
        -noenc \
        -keyout ca.key \
        -out ca.crt \
        -days "$CA_VALIDITY" \
        -sha256 \
        -subj "/C=DE/O=Gruppe10/CN=Gruppe10-Test-CA" \
        -addext "basicConstraints=critical,CA:TRUE,pathlen:0" \
        -addext "keyUsage=critical,keyCertSign,cRLSign"

else
    echo "Test-CA bereits vorhanden."
fi

# Vollständigkeit kontrollieren
if [[ ! -s ca.key || ! -s ca.crt ]]; then
    echo "FEHLER: Test-CA unvollständig."
    exit 1
fi

# Temporäres Arbeitsverzeichnis
work=$(mktemp -d .tls.XXXXXX)
trap 'rm -rf -- "$work"' EXIT

# Server-Schlüssel erstmalig erstellen
if [[ ! -e server.key ]]; then
    echo "Erstelle privaten Serverschlüssel..."
    openssl genrsa -out server.key 3072
fi

# Zertifikat und Schlüssel überprüfen
valid() {
    openssl verify -CAfile ca.crt \
        -purpose sslserver \
        -verify_hostname "$DOMAIN" "$1" &&

    openssl verify -CAfile ca.crt \
        -verify_ip "$SERVER_IP" "$1" &&

    openssl x509 -in "$1" \
        -noout -checkend 1209600 &&

    openssl x509 -in "$1" \
        -pubkey -noout > "$work/pub" &&

    openssl pkey -in server.key \
        -passin pass: -pubout |
        cmp -s - "$work/pub"
}

# Bei Bedarf neues Zertifikat ausstellen
if ! valid server.crt >/dev/null 2>&1; then

    echo "Serverzertifikat wird neu ausgestellt..."

    # Restlaufzeit der CA prüfen
    openssl x509 -in ca.crt -noout \
        -checkend "$((CERT_VALIDITY * 86400 + 60))" ||
        {
            echo "FEHLER: Test-CA zu kurz gültig."
            exit 1
        }

    # Zertifikatsanfrage erstellen
    openssl req -new \
        -key server.key \
        -subj "/CN=$DOMAIN" \
        -out "$work/csr"

    # Zertifikatserweiterungen
    cat > "$work/ext" <<EOF
basicConstraints=critical,CA:FALSE
keyUsage=critical,digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth
subjectAltName=DNS:$DOMAIN,IP:$SERVER_IP,IP:127.0.0.1
EOF

    # Zertifikat signieren
    openssl x509 -req \
        -in "$work/csr" \
        -CA ca.crt \
        -CAkey ca.key \
        -set_serial "0x$(openssl rand -hex 16)" \
        -days "$CERT_VALIDITY" \
        -sha256 \
        -extfile "$work/ext" \
        -out "$work/new.crt"

    # Neues Zertifikat vor Aktivierung prüfen
    valid "$work/new.crt"

    chmod 644 "$work/new.crt"
    mv -f "$work/new.crt" server.crt

    echo "OK: Neues Zertifikat installiert."

else
    echo "OK: Vorhandenes Zertifikat weiterhin gültig."
fi

# Dateiberechtigungen setzen
chmod 600 ca.key server.key
chmod 644 ca.crt server.crt

# Abschlussprüfung
valid server.crt

openssl x509 -in server.crt \
    -noout -subject -issuer -dates

echo "=== TLS-Konfiguration erfolgreich ==="
