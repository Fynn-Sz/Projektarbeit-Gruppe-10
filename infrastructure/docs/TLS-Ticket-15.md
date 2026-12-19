# TLS für den produktiven Webserver

Gruppe 10 · [Ticket #15](https://github.com/Fynn-Sz/Projektarbeit-Gruppe-10/issues/15) · Stand 19.12.2026

Nginx stellt das Webportal unter `https://bbk-it-10.de` bereit. Certbot verwaltet das öffentliche Let's-Encrypt-Zertifikat. Die Test-VM verwendet weiterhin ihre eigene CA. Das produktive Skript wird separat aufgerufen. Der Mailserver ist noch nicht abgedeckt.

## Betrieb und Voraussetzungen

| Datei relativ zu infrastructure/ | Aufgabe |
| --- | --- |
| `config/production.conf` | Zielhost, Domain, Zertifikatspfad, Warnschwellen und HTTPS-Prüfpfad |
| `scripts/08-certbot.sh` | Bestand prüfen, fehlende APT-Pakete installieren, Erstbezug und Timer einrichten |
| `tests/check-certificate.sh` | Lokale Restlaufzeit, Timer, Nginx-Dienst und Syntax prüfen |
| `tests/check-production-tls.sh` | HTTPS-Anfrage an die Anmeldeseite mit Zertifikatsprüfung und erwartetem HTTP-Status 200 |

Ziel ist der Ubuntu-Server `Maschinenverleih` mit laufendem Nginx und passendem HTTP-Serverblock. Das Skript prüft zusätzlich feste Zielwerte für Hostname, Domain, Zertifikatsname und Basisverzeichnis. Zertifikate, private Schlüssel und ACME-Kontodaten bleiben außerhalb des Repositorys.

## Prüfung und Bereitstellung

Alle Befehle ab dem Verzeichnis `infrastructure/` auf dem Zielserver ausführen. Für Aufrufe mit sudo ausschließlich geprüfte Skripte und Konfigurationen verwenden, die Dritte nicht verändern können. Die lokale Zertifikatsprüfung lädt die Konfiguration als Shell-Code.

```bash
sudo ./scripts/08-certbot.sh --check
sudo ./tests/check-certificate.sh
./tests/check-production-tls.sh
```

Der Prüfmodus meldet fehlende Voraussetzungen. Der HTTPS-Test lässt sich zusätzlich von einem externen Rechner ausführen. Die lokale Laufzeitprüfung warnt bei höchstens 30 Tagen Restlaufzeit (Exit 1) und meldet höchstens 14 Tage als kritisch (Exit 2).

### Bestehende Installation

```bash
sudo ./scripts/08-certbot.sh --apply
```

Bei vollständigem Bestand überspringt das Skript die Neuanforderung. Es aktiviert und startet den Certbot-Timer und prüft das lokale Zertifikat einschließlich Hostname und Vertrauenskette. Bei unvollständigem Bestand bricht es ab. In diesem Fall zuerst die Certbot-Konfiguration und die Dateipfade prüfen. Keine Zertifikatsdateien löschen.

### Erstbezug auf einem neu eingerichteten Zielserver

Vorab öffentliches DNS, Erreichbarkeit auf Port 80, passenden Nginx-Serverblock und eine Sicherung der Nginx-Konfiguration prüfen. Für den Erstbezug sind eine erreichbare Kontaktadresse in `ACME_EMAIL` und die ausdrückliche Zustimmung zu den Let's-Encrypt-Bedingungen über `ACME_TOS_ACCEPTED=yes` erforderlich. Beide Werte beim Aufruf an den sudo-Prozess übergeben. Das Nginx-Plugin kann die Konfiguration und HTTP-Weiterleitung ändern. Den Erstbezug anschließend mit allen drei Prüfungen kontrollieren.

## Erneuerung

`certbot.timer` plant zweimal täglich eine Prüfung mit zufälliger Verzögerung von bis zu zwölf Stunden. Certbot entscheidet über die Fälligkeit. Die Simulation kann Nginx vorübergehend neu laden.

```bash
systemctl list-timers --all certbot.timer
sudo certbot renew --cert-name bbk-it-10.de --dry-run
```

## Testprotokoll

| Datum | Prüfung | Ergebnis |
| --- | --- | --- |
| 18.12.2026 | Qualys SSL Labs | A+, TLS 1.2 und 1.3, keine schwachen Cipher Suites im Bericht |
| 18.12.2026 | Zwei Certbot-Simulationen | Beide erfolgreich. Laut Ticket 425 Messungen ohne Abweichung von HTTP 302 und TLS-Prüfwert 0. Die Startseite leitet auf /anmelden weiter. |
| 19.12.2026 | Prüfmodus und erneuter Aufruf mit --apply | Jeweils Exit 0. Certbot 2.9.0 erkannte das vorhandene Zertifikat. Keine Neuanforderung. |
| 19.12.2026 | Lokale Prüfung | Nginx aktiv und Syntax gültig. Timer aktiv und für den Systemstart aktiviert. Zertifikat gültig bis 10.02.2027, 12:30:07 UTC. |
| 19.12.2026 | HTTPS auf /anmelden vom Server | HTTP 200, TLS-Prüfwert 0, Antwortzeit 0,054366 s |

SHA-256-Fingerabdruck des lokal gespeicherten Serverzertifikats vor und nach dem geprüften Aufruf von `--apply`

```text
1E:39:F3:94:C7:77:04:88:A8:09:68:F6:26:2B:64:5D:F9:CC:D8:9D:43:73:2F:E8:10:75:F9:B0:87:0C:37:56
```

Das Serverzertifikat blieb bei diesem Lauf unverändert. Der Vergleich erfasst keine Änderungen an anderen Dateien oder Diensten.

## Offene Nachweise

- Erstinstallation mit fehlenden Paketen und erstmaligem Zertifikatsbezug unter realen Bedingungen prüfen.
- Bei der nächsten regulären Erneuerung den Austausch des öffentlich ausgelieferten Zertifikats und die Erreichbarkeit protokollieren. Stichproben können kurze Unterbrechungen übersehen.
- Mailserver nach Klärung der DNS-Zuständigkeit separat einbinden und testen.
