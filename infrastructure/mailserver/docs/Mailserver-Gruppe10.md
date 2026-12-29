# Testprotokoll vom 29.12.2026

## Nachweise zu #38 und #39

- Interne Testmail über STARTTLS auf 587 übergeben, per LMTP zugestellt und über IMAPS auf 993 abgerufen.
- Vor der GMX-Umstellung bestanden sieben Zugriffstests auf 587, sechs auf 465 und zwei auf 25. Fremde Empfänger, unberechtigte Absender und unzulässiges Relay wurden abgewiesen.
- Drei Nachrichten von GMX manuell übernommen. Die Antwort auf TEST-2026-001 erschien nach Aktivierung des automatischen Abrufs als UID 5 im internen Posteingang.
- TEST-2026-002 manuell über das Anwendungskonto eingeliefert. Postfix übergab die Nachricht nach Amavis mit verifiziertem TLS 1.3 an GMX. SMTP 250, Warteschlange leer, Eingang in Outlook bestätigt.
- TLS-Prüfung aus dem Netz gruppe10-mail-app mit temporärem Container erfolgreich. Nach Neuerstellung des Mailcontainers liefen alle vier Dienste.

## Offen zu #13 und #38

Negative Zugriffstests nach Relay-Wechsel wiederholen. Vollständigen Host-Neustart, Sicherung der Maildaten und isolierten Restore prüfen. Öffentliche DNS-Einträge und Zustellung an die eigene Domain sind offen. Die Webanwendung hat den Testversand noch nicht ausgelöst.
