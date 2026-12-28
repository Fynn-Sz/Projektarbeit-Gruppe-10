#!/usr/bin/env bash
set -euo pipefail

umask 077

BASE="/var/backups/maschinenverleih"
COMPOSE="/home/jan/monitoring/compose.postgres-test.yaml"
CONFIG="/home/jan/monitoring"

if [[ "$(hostname)" != "maschinenverleih-test" ]]; then
    echo "FEHLER: Nur auf der Test-VM erlaubt."
    exit 1
fi

if [[ "$EUID" -ne 0 ]]; then
    echo "FEHLER: Root-Rechte erforderlich."
    exit 1
fi

START=$(date +%s)
TMP=""

cleanup() {
    if [[ -n "$TMP" && -d "$TMP" ]]; then
        rm -rf -- "$TMP"
    fi
}

trap cleanup EXIT

echo "=== PostgreSQL-Testsicherung ==="

TMP=$(mktemp -d "$BASE/postgresql/.tmp-XXXXXX")

docker compose -f "$COMPOSE" exec -T postgres-test \
    pg_dump -U postgres -Fc maschinenverleih_test \
    > "$TMP/maschinenverleih_test.dump"

test -s "$TMP/maschinenverleih_test.dump"

docker compose -f "$COMPOSE" exec -T postgres-test \
    pg_restore --list \
    < "$TMP/maschinenverleih_test.dump" > /dev/null

(
    cd "$TMP"
    sha256sum maschinenverleih_test.dump > SHA256SUMS
    sha256sum -c SHA256SUMS
)

ZIEL="$BASE/postgresql/$(date +%F_%H%M%S)-${TMP: -6}"
mv -T "$TMP" "$ZIEL"
TMP=""

echo "OK: Datenbanksicherung erstellt."
echo "$ZIEL"

echo "=== Konfigurationssicherung ==="

TMP=$(mktemp -d "$BASE/konfiguration/.tmp-XXXXXX")

tar -czf "$TMP/konfiguration.tar.gz" \
    -C "$CONFIG" \
    compose.yaml \
    compose.postgres-test.yaml \
    compose.postgres-exporter.yaml \
    prometheus.yml \
    datasource.yml \
    blackbox.yml

tar -tzf "$TMP/konfiguration.tar.gz" > /dev/null

(
    cd "$TMP"
    sha256sum konfiguration.tar.gz > SHA256SUMS
    sha256sum -c SHA256SUMS
)

ZIEL="$BASE/konfiguration/$(date +%F_%H%M%S)-${TMP: -6}"
mv -T "$TMP" "$ZIEL"
TMP=""

echo "OK: Konfigurationssicherung erstellt."
echo "$ZIEL"

ENDE=$(date +%s)

echo "========================================"
echo "Gesamtdauer: $((ENDE-START)) Sekunden"
echo "Testsicherungen erfolgreich abgeschlossen."
echo "========================================"
