#!/usr/bin/env bash
# Ticket 15. Nur fuer den Webserver. Voraussetzung: laufender Nginx
# mit passendem HTTP-vHost, oeffentlichem DNS und erreichbar auf Port 80.
# Ohne Argumente oder mit --check nur pruefen. --apply kann Nginx aendern.
set -euo pipefail
export PATH=/usr/sbin:/usr/bin:/sbin:/bin
die() { echo "FEHLER: $*" >&2; exit 1; }
mode=${1:---check}
[[ $# -le 1 && ( $mode == --check || $mode == --apply ) ]] || die "Aufruf: $0 [--check|--apply]"
(( EUID == 0 )) || die "Auf dem Zielserver mit sudo ausführen."
conf="$(cd "$(dirname "$0")/../config" && pwd)/production.conf"
# Nur die vier benötigten Werte lesen. Keine Shell-Befehle als root laden.
read_setting() {
    local value
    value=$(sed -n "s/^$1=\"\\([A-Za-z0-9._/-]*\\)\"$/\\1/p" "$conf")
    [[ -n $value && $value != *$'\n'* ]] || die "Konfiguration prüfen: $1"
    printf '%s' "$value"
}
host=$(read_setting PRODUCTION_HOSTNAME)
domain=$(read_setting PRODUCTION_DOMAIN)
name=$(read_setting CERT_NAME)
base=$(read_setting CERT_DIR)
[[ $(hostname) == "$host" && $host == Maschinenverleih ]] || die "Falscher Server."
[[ $domain == bbk-it-10.de && $name == "$domain" && $base == /etc/letsencrypt/live ]] || die "Unerwartetes Zertifikatsziel."
live="$base/$name"
renew="/etc/letsencrypt/renewal/$name.conf"
systemctl is-active --quiet nginx || die "Nginx ist inaktiv."
nginx -t
[[ ! -e /snap/bin/certbot ]] || die "Snap-Installation prüfen."
missing=()
for pkg in certbot python3-certbot-nginx; do
    if [[ $(dpkg-query -W -f='${Status}' "$pkg" 2>/dev/null || true) != 'install ok installed' ]]; then
        missing+=("$pkg")
    fi
done
new=no
if [[ -e "$live" || -L "$live" || -e "$renew" || -e /etc/letsencrypt/archive/"$name" ]]; then
    [[ -s "$live/fullchain.pem" && -s "$live/privkey.pem" && -s "$renew" ]] || die "Unvollständiger Bestand. Manuell prüfen."
    echo "Bestehendes Zertifikat erkannt. Keine Neuanforderung."
else
    new=yes
    echo "Erstbezug erforderlich."
fi
if [[ $mode == --apply ]]; then
    if [[ $new == yes ]]; then
        [[ ${ACME_EMAIL:-} == *@*.* && ${ACME_TOS_ACCEPTED:-} == yes ]] || die "Erstbezug erfordert ACME_EMAIL und Zustimmung zu den Let's-Encrypt-Bedingungen (ACME_TOS_ACCEPTED=yes)."
    fi
    if (( ${#missing[@]} )); then
        apt-get update
        apt-get install -y --no-remove "${missing[@]}"
    fi
    if [[ $new == yes ]]; then
        certbot --nginx --non-interactive --agree-tos --email "$ACME_EMAIL" \
            --redirect --key-type ecdsa --cert-name "$name" -d "$domain"
        nginx -t
    fi
    systemctl enable --now certbot.timer
elif (( ${#missing[@]} )); then
    die "Fehlende Pakete: ${missing[*]}"
elif [[ $new == yes ]]; then
    die "Kein Zertifikat vorhanden. Prüfmodus beendet."
fi
certbot --version
openssl x509 -in "$live/fullchain.pem" -noout -subject -enddate
openssl verify -verify_hostname "$domain" -purpose sslserver \
    -untrusted "$live/fullchain.pem" "$live/fullchain.pem"
systemctl is-enabled --quiet certbot.timer || die "Timer nicht aktiviert."
systemctl is-active --quiet certbot.timer || die "Timer läuft nicht."
echo "OK: Zertifikat, Nginx-Konfiguration und Certbot-Timer geprüft."
