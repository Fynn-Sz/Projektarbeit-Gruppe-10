#!/usr/bin/env bash
set -euo pipefail

DIR="/var/lib/node_exporter/textfile_collector"
TMP="$(mktemp "$DIR/container_names.tmp.XXXXXX")"

trap 'rm -f "$TMP"' EXIT

{
    echo '# HELP gruppe10_container_info Docker container name mapping'
    echo '# TYPE gruppe10_container_info gauge'

    docker ps --format '{{.ID}} {{.Names}}' |
    while read -r id name; do
        printf 'gruppe10_container_info{container_id="%s",container_name="%s"} 1\n' \
            "$id" "$name"
    done
} > "$TMP"

chmod 644 "$TMP"
mv "$TMP" "$DIR/container_names.prom"
