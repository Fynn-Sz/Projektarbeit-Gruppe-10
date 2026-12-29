# Mailserver · Gruppe 10

Docker Mailserver 17 mit Postfix, Dovecot, Amavis und Fetchmail. Der Testbetrieb verwendet GMX für den externen Versand und den Abruf. Die alternative Resend-Konfiguration bleibt separat.

## Vorbereitung auf dem Server

1. In einem eigenen Verzeichnis mit Docker Compose arbeiten. Auf dem bestehenden Server liegt die Installation in /opt/maschinenverleih/mailserver/intern. Vorlagen niemals direkt über die laufende Installation kopieren.
2. .env.example in eine lokale .env übernehmen. Das interne Docker-Netz gruppe10-mail-app und das ausgehende Netz gruppe10-mail-relay müssen bereits existieren. Nur das zweite benötigt eine externe Route.
3. In der lokalen Kopie die Testadresse in recipients.pcre und transport.pcre desselben Relay-Verzeichnisses ersetzen. Punkte in regulären Ausdrücken maskieren. In relay-gmx/generic.pcre beide Absender auf die bei GMX eingetragene Adresse setzen. Die Regeln vor Aktivierung mit postmap prüfen.
4. TLS-Zertifikat und Schlüssel gemäß compose.yaml bereitstellen. Konten info.gruppe10, test.gruppe10 und noreply unter bbk-it-10.de sowie den Alias postmaster auf das Info-Konto lokal einrichten. Die Kontodaten und Schlüssel werden separat verwaltet.
5. Unter /etc/gruppe10-mailserver die Dateien gmx-relay-password und fetchmail.cf ausschließlich für root lesbar bereitstellen. Die SMTP-Tabelle benötigt den Schlüssel [mail.gmx.net]:587. Fetchmail verwendet IMAP mit TLS, Zertifikatsprüfung und keep. Der Abruf erfolgt alle 300 Sekunden an info.gruppe10@bbk-it-10.de. Keine Passwörter in Git ablegen.
6. Mit docker compose config --quiet und docker compose config --networks die Konfiguration prüfen. Erwartet werden mail-internal, mail-relay und mail-app. Erst nach Prüfung der lokalen Werte mit docker compose up -d --wait mailserver starten.

## Betrieb

Mit docker compose exec -T mailserver supervisorctl status fetchmail postfix dovecot amavis und docker compose exec -T mailserver postqueue -p die Dienste und Warteschlange prüfen. Es sind keine Mailports auf dem Host veröffentlicht. Das ausgehende Netz ist nicht auf GMX beschränkt.

Die Vorlagen allein ersetzen keine Wiederherstellung der Konten, Zertifikate und Postfachdaten. Siehe [Testprotokoll](docs/Mailserver-Gruppe10.md) und [Übergabe](docs/Integration-Webanwendung.md).
