# Prüfprotokoll · Alter der PostgreSQL-Testsicherung

Gruppe 10 · 28.12.2026 · #14, #42 und #22

**Ergebnis: bestanden auf der Test-VM.** Prometheus löste erst die Warnung und anschließend den kritischen Alarm aus. Nach einer manuell angestoßenen Sicherung endete der Alarm automatisch.

## Versuchsaufbau

Auf `maschinenverleih-test` erstellt `sudo ./backup-test.sh` manuell ein PostgreSQL-Archiv und ein Konfigurationsarchiv. Der systemd-Timer prüft die Sicherungen jede Minute. Node Exporter stellt die Messwerte für Prometheus bereit. Abruf und Regelauswertung erfolgen jeweils alle 30 Sekunden.

| Sicherung | Warnung ab | Kritisch ab |
| --- | ---: | ---: |
| PostgreSQL | 40 Minuten | 60 Minuten |
| Konfiguration | 25 Stunden | 26 Stunden |

## Beobachtungen

Zeitangaben in MEZ. Die VM protokolliert in UTC.

| Schritt | Nachweis |
| --- | --- |
| 16:09:20 · Erste Sicherung | Je ein Verzeichnis, beide Prüfsummen gültig, beide Statuswerte 0. |
| Sicherung bewusst ausbleiben lassen | Grafana zeigte „Warnung“. Prometheus meldete `BackupWarnung firing ['postgresql']`. Status PostgreSQL 1, Konfiguration 0. |
| Ab 60 Minuten | `BackupKritisch firing ['postgresql']`. Status PostgreSQL 2, Konfiguration 0. Die genaue Auslösezeit wurde nicht protokolliert. |
| 17:21:06 · Manuelle Behebung | Beide Archive neu erstellt. Skriptstatus 0. Direkt danach war noch der vorige Messwert sichtbar. |
| 17:22:46 · Bestätigter Prüflauf | `Result=success`, `ExecMainStatus=0`. Je zwei Verzeichnisse, beide Prüfsummen 1, beide Statuswerte 0. |
| Abschlusskontrolle | `Geladen: 24 OK: 24` ohne aktive oder ausstehende Alarme. Der genaue Zeitpunkt der Entwarnung ist nicht belegt. |

## Kontrollen auf der Test-VM

```bash
cd ~/monitoring
bash alarm/status.sh
sudo grep -E '^gruppe10_backup_(status|checksum_ok|directories)' /var/lib/node_exporter/textfile_collector/gruppe10_backup.prom
systemctl show gruppe10-backup-metrics.service -p Result -p ExecMainStatus -p ExecMainExitTimestamp
```

Die Kontrolle belegt die altersabhängige Eskalation und automatische Entwarnung. Eine fehlerhafte Prüfsumme, eine Wiederherstellung, der Versand externer Meldungen und die produktive Alarmierung waren nicht Teil dieses Tests.
