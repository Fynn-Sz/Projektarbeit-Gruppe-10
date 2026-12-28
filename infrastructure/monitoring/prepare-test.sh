#!/usr/bin/env bash
# Nur für die UTM-Testmaschine. Startet keine Dienste.
set -euo pipefail
cd "$(dirname "$0")"
[[ $(hostname) == maschinenverleih-test ]] || { echo "Falscher Host"; exit 1; }
[[ $EUID -ne 0 ]] || { echo "Bitte als jan ausführen."; exit 1; }
sudo -v
resolve_image() {
    local tag="$1:latest" digest
    sudo docker pull "$tag" >&2
    digest=$(sudo docker image inspect --format '{{index .RepoDigests 0}}' "$tag")
    [[ $digest =~ @sha256:[0-9a-f]{64}$ ]] || return 1
    printf '%s' "$digest"
}
if [[ ! -e images.env ]]; then
    prom=$(resolve_image prom/prometheus)
    graf=$(resolve_image grafana/grafana)
    printf 'PROMETHEUS_IMAGE=%s\nGRAFANA_IMAGE=%s\n' "$prom" "$graf" >images.env
fi
dc=(sudo docker compose --env-file images.env -f compose.yaml)
"${dc[@]}" config --quiet
"${dc[@]}" config --images
"${dc[@]}" pull
"${dc[@]}" run --rm --no-deps --entrypoint /bin/promtool prometheus check config /etc/prometheus/prometheus.yml
echo 'OK: Compose und Prometheus geprüft. Grafana wurde noch nicht gestartet.'
