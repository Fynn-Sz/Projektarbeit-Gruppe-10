# Maschinenverleih · Gruppe 10

## Testinfrastruktur für [Ticket 5](https://github.com/Fynn-Sz/Projektarbeit-Gruppe-10/issues/5)

Stand 18.12.2026 · Verantwortlich für die Infrastruktur ist Jan Friedrichs.

Mit `sudo ./install.sh` richtet die Gruppe auf einer vorbereiteten Ubuntu-VM Docker Engine, Compose, Nginx, einen HTML-Platzhalter und HTTPS mit einer lokalen Test-CA ein. Der Abschlusstest prüft den Weg bis zum Inhalt der Testseite. Die Installation umfasst weder die produktive Java-Anwendung noch PostgreSQL, Mailserver oder die Einrichtung der VM selbst.

## Voraussetzungen für den Wiederaufbau

- Eine frische Kopie der ausgeschalteten UTM-Basisinstallation verwenden. Die Vorlage unverändert lassen. Nur eine Kopie gleichzeitig starten, da geklonte Systeme SSH-Hostschlüssel und Netzwerkeinstellungen teilen können.
- Ubuntu Server 24.04 LTS mit systemd und Hostname `maschinenverleih-test`. Getestet auf ARM64 mit 2 CPU-Kernen, 4 GiB RAM und 40 GiB virtueller Festplatte. Das Skript akzeptiert auch AMD64. Der praktische Nachweis dafür steht aus.
- Bash, Python 3, OpenSSL, iproute2, sudo und funktionsfähige Paketquellen. Die VM braucht DNS, eine korrekte Uhrzeit und ausgehenden Zugriff auf Ubuntu, das Docker-Paketarchiv und Docker Hub.
- Auf einer frischen VM müssen TCP 80, 443 und der gewählte Backend-Port verfügbar sein. Der Mac benötigt Zugriff auf SSH und HTTPS der VM.
- Den öffentlichen SSH-Schlüssel des Administrators vorab auf der VM hinterlegen. Privater Schlüssel und Passphrase bleiben auf dem Mac. Den SSH-Hostfingerabdruck bei der ersten Verbindung mit der UTM-Konsole abgleichen. Keine produktiven Zugangsdaten übernehmen.
- Nur geprüfte Projektdateien verwenden. Die Installation läuft mit Root-Rechten und lädt `config/settings.conf` als Shellcode. Schreibzugriff auf Skripte und Konfigurationen auf vertrauenswürdige Personen beschränken.

## Installation

In der UTM-Konsole mit `hostname` und `ip -br -4 addr` Ziel und aktuelle VM-Adresse prüfen. Auf dem Mac im Stammverzeichnis des Projekts die Beispiel-IP durch die aktuelle VM-Adresse ersetzen. Für die frische Kopie wird ein noch nicht vorhandenes Zielverzeichnis vorausgesetzt.

```bash
VM_IP=192.168.64.2
KEY="$HOME/.ssh/maschinenverleih_test"
scp -rp -i "$KEY" infrastructure "jan@$VM_IP:/home/jan/"
ssh -i "$KEY" "jan@$VM_IP"
```

Auf der Test-VM in Bash ausführen.

```bash
cd ~/infrastructure
hostname
bash -c 'set -euo pipefail; source scripts/common.sh; show_config'
```

Stimmen Ziel, IP und Einstellungen, startet folgender Befehl den gesamten Aufbau einschließlich Test.

```bash
sudo ./install.sh
```

Für den protokollierten Wiederaufbau stattdessen **gleich beim ersten Lauf** die folgende Variante verwenden. Bei einem Fehler das Protokoll aufbewahren. Einen erneuten Lauf separat dokumentieren.

```bash
log="$HOME/aufbau-$(date +%Y%m%d-%H%M%S).log"
sudo ./install.sh 2>&1 | tee "$log"
rc=("${PIPESTATUS[@]}")
printf 'Installation=%s Protokollierung=%s\n' "${rc[0]}" "${rc[1]}"
```

Beide Werte müssen 0 sein. Die Dauer im Abschlussbericht umfasst den Skriptlauf einschließlich Funktionstest. VM-Erstellung und Dateiübertragung separat erfassen.

## Konfiguration und Ablauf

| Einstellung | Vorgabe | Bedeutung |
|---|---|---|
| DOMAIN | maschinenverleih.test | DNS-Name im Zertifikat und Nginx |
| SERVER_IP | leer | Automatische IPv4-Auswahl anhand der Route zu 1.1.1.1. Bei mehreren Netzwerkkarten die vom Mac erreichbare Adresse eintragen. |
| BACKEND_PORT | 8080 | Docker bindet den Port an 127.0.0.1 und leitet auf Container-Port 80 weiter. |
| CERT_DIR | /etc/maschinenverleih/tls | Lokale Schlüssel und Zertifikate außerhalb des Repositorys |
| CA_VALIDITY | 365 | Gültigkeit einer neuen Test-CA in Tagen |
| CERT_VALIDITY | 90 | Gültigkeit eines neuen Serverzertifikats in Tagen. Mehr als 14 Tage und kürzer als die verbleibende CA-Laufzeit wählen. |

Alle Werte stehen in `config/settings.conf`. Änderungen anschließend mit dem zentralen Installationsbefehl anwenden.

1. `01-system.sh` prüft Rechte, Ubuntu-Version und Architektur.
2. `02-docker.sh` richtet Docker und das Compose-Plugin ein.
3. `03-nginx.sh` installiert Nginx, curl und gettext-base.
4. `04-placeholder.sh` startet den Platzhalter aus `config/placeholder/` und prüft den Inhalt.
5. `05-reverse-proxy.sh` erstellt die HTTP-Konfiguration aus der Vorlage.
6. `07-https-proxy.sh` ruft `06-https.sh` auf, aktiviert HTTPS und prüft die Weiterleitung. HTTP bleibt in dieser Testumgebung separat erreichbar.
7. `tests/check.sh` prüft Dienste, Autostart, Container, Erreichbarkeit, TLS und Seiteninhalt. Für einen separaten Test auf der VM `sudo ./tests/check.sh` ausführen.

Beim Skriptaufruf wird das Serverzertifikat unter anderem bei geänderter IP, geändertem Hostnamen im Zertifikat oder weniger als 14 Tagen Restlaufzeit neu ausgestellt. Eine zeitgesteuerte Erneuerung ist hier noch nicht eingerichtet. Bei zu kurzer CA-Restlaufzeit muss die Test-CA kontrolliert ersetzt werden. Private Schlüssel niemals ins Repository oder in Testprotokolle kopieren.

## HTTPS vom Mac prüfen

Auf der VM das öffentliche CA-Zertifikat bereitstellen. Bei geändertem CERT_DIR den Pfad anpassen.

```bash
sudo install -m 0644 /etc/maschinenverleih/tls/ca.crt /home/jan/gruppe10-test-ca.crt
```

Im Mac-Terminal mit der aktuellen IP und dem konfigurierten Namen testen. Eine neue VM kann eine neue CA besitzen. Daher die öffentliche CA für jeden Wiederaufbau erneut über die geprüfte SSH-Verbindung beziehen.

```bash
VM_IP=192.168.64.2
DOMAIN=maschinenverleih.test
D=$(mktemp -d)
scp -i ~/.ssh/maschinenverleih_test "jan@$VM_IP:/home/jan/gruppe10-test-ca.crt" "$D/ca.crt" &&
curl -fsS --max-time 10 --cacert "$D/ca.crt" \
  --resolve "$DOMAIN:443:$VM_IP" "https://$DOMAIN/" \
  -o "$D/seite.html" \
  -w 'HTTP=%{http_code} TLS=%{ssl_verify_result} Zeit=%{time_total}s\n' &&
grep -F 'Platzhalterdienst erreichbar' "$D/seite.html"
```

Erwartet werden HTTP 200, TLS 0 und der Prüftext. Die Namenszuordnung gilt nur für diesen Aufruf. Der Test belegt die Vertrauenskette zur lokalen CA. Öffentliche DNS-Auflösung und öffentliches Zertifikatsvertrauen sind getrennt zu prüfen.

## Nachweise und offene Tests

| Test | Ergebnis |
|---|---|
| HTTPS vom Mac vor der dynamischen Umstellung | HTTP 200, TLS 0, erwarteter Inhalt, 21,045 ms |
| Erneute Installation mit dynamischer Konfiguration am 18.12.2026 | 8 Sekunden, Status 0 auf eingerichteter ARM64-VM. Docker 29.10.2, Compose 5.8.1, Nginx 1.24.0 |
| Erster Aufbau auf frischer Basiskopie | Offen |
| Zugriff vom Mac nach dem frischen Aufbau | Offen |

Für Ticket 5 beim Wiederaufbau Datum, verwendeten Git-Stand, Ausgangszustand, VM-IP, Befehl, Dauer, Exit-Code, Fehler und HTTPS-Ergebnis einschließlich Seiteninhalt protokollieren. Die Pakete und das Image `nginx:alpine` sind nicht versionsfest. Deshalb die tatsächlich installierten Versionen je Lauf ergänzen.
