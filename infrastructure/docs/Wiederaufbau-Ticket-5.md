# Wiederaufbau der Testinfrastruktur

**Gruppe 10 · Maschinenverleih · Ticket #5 · Jan Friedrichs · 18.12.2026**

**Bestanden.** Auf einer frischen Kopie der Ubuntu-Basis-VM stellte der Installationslauf die Web- und Containerdienste in 45 Sekunden bereit. Der Mac erreichte den Platzhalter über HTTPS mit der neu erstellten Test-CA.

## Ausgangslage und Messgrenze

- Git-Stand `93abb62` auf `feature/5-infrastructure`, 17 Dateien aus `infrastructure/`.
- UTM, Ubuntu Server 24.04.5 LTS, ARM64, 2 CPU-Kerne, 4 GiB RAM. Vor dem Lauf waren 26 GiB auf dem Root-Dateisystem frei.
- Host `maschinenverleih-test`, IPv4 `192.168.64.2` über enp0s1. Die automatische IP-Ermittlung lieferte dieselbe Adresse. Docker und Nginx waren über `command -v` nicht auffindbar.
- Die Messung begann nach dem Klonen der VM, dem SSH-Zugang, dem Entpacken des Archivs und der sudo-Anmeldung. Sie umfasst den Skriptlauf einschließlich der internen Tests. Der externe Clienttest folgte separat.

## Durchführung und Ergebnisse

Im entpackten Verzeichnis `~/infrastructure` startete Jan den Wiederaufbau mit `sudo ./install.sh`. Der protokollierte Aufruf in Bash lautete

```bash
sudo ./install.sh 2>&1 | tee "$LOG"
STATUS=("${PIPESTATUS[@]}")
```

| Prüfung | Beobachtung | Bewertung |
|---|---|---|
| Installation und Protokollierung | 45 s, beide Exit-Codes 0 | Bestanden |
| Docker Engine und Compose | 29.10.2 und v5.8.1 | Bestanden |
| Nginx und Konfigurationstest | 1.24.0, Syntax gültig | Bestanden |
| Docker-Platzhalter | 127.0.0.1:8080 → 80/tcp, aktiv | Bestanden |
| Interner Infrastrukturtest | 0 Fehler, Restlaufzeit über 14 Tage | Bestanden |
| Fehlgeschlagene systemd-Units | 0 nach dem Lauf | Bestanden |
| HTTPS vom Mac | HTTP 200, TLS-Prüfwert 0 | Bestanden |
| Inhalt beim zweiten Abruf | Titel und Prüftext stimmen | Bestanden |

## HTTPS-Nachweis vom Mac

Das öffentliche Zertifikat der neuen Test-CA wurde per SCP vom Testsystem übernommen. curl verwendete diese CA nur für den Aufruf. Die feste Zuordnung über --resolve prüfte den Namen im Zertifikat ohne öffentliche DNS-Abfrage.

```bash
curl --cacert ~/Downloads/gruppe10-rebuild-ca.crt \
  --resolve maschinenverleih.test:443:192.168.64.2 \
  -sS -o /dev/null \
  -w 'HTTP=%{http_code} TLS=%{ssl_verify_result} Zeit=%{time_total}s\n' \
  https://maschinenverleih.test/

curl --cacert ~/Downloads/gruppe10-rebuild-ca.crt \
  --resolve maschinenverleih.test:443:192.168.64.2 \
  -sS https://maschinenverleih.test/ \
  | grep -E 'title|Platzhalterdienst'
```

Der erste Abruf dauerte 0,020040 Sekunden (20,04 ms). Das ist eine Einzelmessung. Der zweite Abruf bestätigte den Seitentitel „Maschinenverleih – Gruppe 10“ und den Text „Platzhalterdienst erreichbar“.

## Integrität des übertragenen Archivs

Auf dem Mac wurde das Archiv aus dem lokalen Commit erzeugt. Die dokumentierte SHA-256-Prüfsumme der Quelldatei lautet

```text
a30d699d64a66611ab53aea2a56543a49b2f7515e588cf915474cb8d46b28ef0
```

Jan bestätigte den Abgleich auf der VM im Gespräch. Der Zielwert liegt im vorliegenden Terminalauszug nicht separat vor. Der spätere Aufruf im Mac-Homeverzeichnis scheiterte am Dateipfad. Für einen erneuten Vergleich gelten diese Befehle.

```bash
# Mac
shasum -a 256 ~/Projekte/Gruppe10/infrastructure-rebuild.tar.gz
# Wiederaufbau-VM
sha256sum ~/infrastructure-rebuild.tar.gz
```

## Aussagekraft und Grenzen

Der Test belegt den Aufbau des Platzhalterdienstes hinter Nginx auf der vorbereiteten ARM64-VM. Öffentliche Zertifikatsgültigkeit, AMD64, das produktive Anwendungssystem und die Wiederherstellung von Kundendaten waren nicht Gegenstand dieses Tests. Die 45 Sekunden sind daher keine Wiederanlaufzeit des gesamten Maschinenverleihs.
