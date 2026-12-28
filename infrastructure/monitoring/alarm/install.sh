#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $(hostname) == maschinenverleih-test && $EUID != 0 ]]
dc(){ sudo docker compose --env-file images.env "$@"; }
id=$(dc ps -q prometheus)
img=$(sudo docker inspect -f '{{.Image}}' "$id")
check(){ sudo docker run --rm --network none -v "$PWD/alarm:/check:ro" -w /check --entrypoint /bin/promtool "$img" "$@"; }
check check rules gruppe10-alerts.yml
check test rules test.yml
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
cp compose.yaml prometheus.yml "$tmp/"
python3 - "$tmp" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
for filename,key,line,guard in [('compose.yaml','      - ./prometheus.yml:/etc/prometheus/prometheus.yml:ro','      - ./alarm/gruppe10-alerts.yml:/etc/prometheus/gruppe10-alerts.yml:ro','/etc/prometheus/gruppe10-alerts.yml'),('prometheus.yml','scrape_configs:', 'rule_files:\n  - /etc/prometheus/gruppe10-alerts.yml\n','rule_files:')]:
 f=p/filename
 s=f.read_text()
 if line in s: continue
 if guard in s or s.count(key)!=1:sys.exit('Abweichende Konfiguration: '+filename)
 f.write_text(s.replace(key,(key+'\n'+line if filename=='compose.yaml' else line+'\n'+key)))
PY
sudo docker run --rm --network none --entrypoint /bin/promtool -v "$tmp/prometheus.yml:/etc/prometheus/prometheus.yml:ro" -v "$PWD/alarm/gruppe10-alerts.yml:/etc/prometheus/gruppe10-alerts.yml:ro" "$img" check config /etc/prometheus/prometheus.yml
dc -f "$tmp/compose.yaml" --project-directory "$PWD" config --quiet
backup=$(mktemp -d "$HOME/monitoring-vor-alarm.XXXXXX")
cp compose.yaml prometheus.yml "$backup/"
echo "Sicherung: $backup"
cp "$tmp/compose.yaml" "$tmp/prometheus.yml" .
dc up -d --force-recreate --no-deps prometheus
echo "Nach 60 Sekunden: bash alarm/status.sh"
