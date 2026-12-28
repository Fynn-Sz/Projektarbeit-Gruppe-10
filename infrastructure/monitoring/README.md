# Maschinenverleih · Monitoring der Gruppe 10

Stand 28.12.2026 · Tickets #14 und #42 · Backup-Prüfung für #22

## Messorte

Auf der Ubuntu-Test-VM `maschinenverleih-test` (ARM64) erfasst Prometheus alle 30 Sekunden die Messwerte. Grafana nutzt die Datenquelle `gruppe10-prometheus`. Die Aufbewahrung ist auf sieben Tage und 1 GB begrenzt.

| Quelle | Messumfang |
| --- | --- |
| Node Exporter | CPU, RAM, Root-Dateisystem, Netzwerk und Textfile-Metriken der VM |
| cAdvisor | CPU und RAM pro Docker-ID. Ein Hostdienst ergänzt die Namen alle 30 Sekunden. |
| Blackbox Exporter | HTTPS-Anfrage an die produktive Anmeldeseite https://bbk-it-10.de/anmelden mit erwartetem Status 200, Prüfdauer und Zertifikatsablauf |
| PostgreSQL Exporter | PostgreSQL 16 der Test-VM, Datenbank `maschinenverleih_test`, Rolle `maschinenverleih_monitoring` mit pg_monitor |
| Backup-Prüfdienst | Alter und Prüfsumme des jeweils neuesten Testarchivs, Archivgröße und Anzahl der Verzeichnisse |

Die HTTPS-Erfolgsquote bezieht sich auf erfasste Prüfungen. Bei ausgeschalteter VM entstehen Messlücken. Die lokale Alarmierung kann einen vollständigen Ausfall der eigenen VM nicht melden.

## Betrieb der eingerichteten Test-VM

Die Befehle setzen den vorhandenen Arbeitsstand unter `/home/jan/monitoring` voraus. Vor dem Start die Docker-Netze, die Bridge-Adresse 172.19.0.1 und die Netzwerkschnittstelle enp0s1 prüfen. Die beiden Compose-Projekte für PostgreSQL benötigen die Testumgebung. Der Exporter nutzt beide bestehenden Netze.

```bash
cd ~/monitoring
sudo docker compose --env-file images.env up -d
sudo docker compose -f compose.postgres-test.yaml up -d --wait
sudo docker compose -f compose.postgres-exporter.yaml up -d
systemctl list-timers --all | grep gruppe10
bash alarm/status.sh
```

Die lokale Datei `images.env` enthält PROMETHEUS_IMAGE und GRAFANA_IMAGE. Passwortdateien für Grafana sowie PostgreSQL liegen unter `/etc/gruppe10-monitoring/` außerhalb von Git. Die Hostdienste für Containernamen und Backup-Metriken müssen separat installiert sein. Diese Anleitung beschreibt den Wiederanlauf, eine Neuinstallation aus einem leeren System ist noch zu testen.

## Grafana öffnen

Auf dem Mac den Tunnel starten und das Terminal offen lassen.

```bash
ssh -N -o ExitOnForwardFailure=yes -i ~/.ssh/maschinenverleih_test -L 127.0.0.1:3000:127.0.0.1:3000 jan@192.168.64.2
```

Unter http://127.0.0.1:3000 das Dashboard über **Dashboards → New → Import** aus `dashboards/maschinenverleih.json` laden.

## Alarmierung und Grenzen

Die 24 Regeln liegen in `alarm/gruppe10-alerts.yml`. Der Regeltest in `alarm/test.yml` simuliert die Zustandswechsel der Backup-Alarme. Die tatsächliche Auswertung lässt sich mit `bash alarm/status.sh` prüfen. Externe Benachrichtigungen und die Übernahme auf den Produktivserver sind offen.

[Praktischer Alarmtest vom 28.12.2026](Alarmtest-2026-12-28.md)
