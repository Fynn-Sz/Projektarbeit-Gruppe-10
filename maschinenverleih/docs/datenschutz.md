# Datenschutz

Stand: Dezember 2026. Grundlage ist eine Recherche zu DSGVO, BDSG, TDDDG, Leitlinien der Datenschutzkonferenz (DSK) und EU AI Act. Die Quellen stehen am Ende.
Das ist keine Rechtsberatung, aber der übliche Standard für eine öffentlich erreichbare Web-Anwendung.

## Umgesetzt

- **Datenschutzerklärung** unter `/datenschutz` (Art. 13 DSGVO):
  - Ohne Anmeldung erreichbar und von jeder Seite über die Fußzeile verlinkt, auch von der Anmeldeseite.
  - Zusätzlich verlinkt unter „Meine Daten“.
  - Vorlage: `templates/datenschutz.html`. Test: `web/DatenschutzIntegrationTest`.
- **Hilfe-Assistent (Chat):** eigener Abschnitt in der Datenschutzerklärung, immer sichtbar, weil die Funktion live ist. Regelbasiert, ohne KI und ohne Drittanbieter, keine Speicherung (siehe unten und [chatbot-konzept.md](chatbot-konzept.md)).
- **Abschnitte für geplante Funktionen** sind vorbereitet und erscheinen erst, wenn die Funktion live ist. Eine Datenschutzerklärung darf nur beschreiben, was tatsächlich passiert.

| Einstellung | Umgebungsvariable | Wirkung |
|---|---|---|
| `app.datenschutz.google-anmeldung` | `DATENSCHUTZ_GOOGLE_ANMELDUNG` | Abschnitt „Anmeldung mit Google“ |
| `app.datenschutz.tickets` | `DATENSCHUTZ_TICKETS` | Abschnitt „Anliegen an den Kundenservice (Ticketsystem)“ |

## Offene Punkte für das Team (nach Priorität)

1. **Echte Altdaten:**
   - Die Datenbank enthält aus dem Vorsystem importierte Kundendaten (`Altdaten/`). Wenn das echte Personen sind, braucht deren Verarbeitung in einem öffentlich erreichbaren Schulprojekt eine Rechtsgrundlage. Außerdem müssen die Betroffenen nach Art. 14 DSGVO informiert werden.
   - **Empfehlung:** Auf dem Server nur Test- oder pseudonymisierte Daten verwenden. Dann entfällt das Problem.
2. **Server-Logs auf 7 Tage begrenzen** (Aufgabe Serveradministration). Die Datenschutzerklärung verspricht das.
   - **nginx:** `access_log` und `error_log` enthalten IP-Adressen. Rotation einrichten, z. B. mit `logrotate`: `daily`, `rotate 7`.
   - **Docker:** Docker rotiert Container-Logs **standardmäßig nicht**. Für App und nginx `--log-opt max-size=10m --log-opt max-file=7` setzen oder in `daemon.json` als Standard eintragen.
   - Kein Tomcat-Access-Log einschalten (`server.tomcat.accesslog.enabled` bleibt aus).
3. **STRATO (Hoster):**
   - Im STRATO-Kundenkonto prüfen, ob der Vertrag zur Auftragsverarbeitung (Art. 28) abgeschlossen ist, und ihn sonst abschließen. STRATO bezeichnet sich in der eigenen Datenschutzerklärung als Auftragsverarbeiter und verweist auf diese Vereinbarung.
   - Prüfen, in welchem Rechenzentrum der Server steht. Die Datenschutzerklärung sagt „EU“. Laut WHOIS gehört die Server-IP zu einem Netz der IONOS SE; STRATO und IONOS gehören beide zur United-Internet-Gruppe.
4. **Mailserver (`mail.bbk-it-10.de`):** Klären, wer ihn betreibt. Betreibt ihr ihn selbst, ist kein Vertrag nötig. Betreibt ihn die Schule oder ein Dritter, braucht es einen Vertrag zur Auftragsverarbeitung mit dem Betreiber.
5. **Rolle von Jan:** Entscheidet ihr gemeinsam über Zwecke und Mittel, seid ihr gemeinsam Verantwortliche (Art. 26). Dann eine kurze schriftliche Vereinbarung treffen und Jan in der Datenschutzerklärung nennen. Sonst arbeitet Jan auf Weisung (Art. 29).
6. **„Spätestens zum Ende der Projektarbeit löschen“** wirklich umsetzen: Datenbank, Sicherungen und Logs auf dem Server.
7. *Optional:* Als Kontaktadresse statt Gmail die Projektadresse verwenden. Dann fällt die Übermittlung an Google in die USA weg.

## Bewertung

- **Cookie-Banner: nicht nötig.**
  - `JSESSIONID` (Sitzung) und `XSRF-TOKEN` (CSRF-Schutz) sind unbedingt erforderlich (§ 25 Abs. 2 Nr. 2 TDDDG).
  - `theme` im localStorage wird erst geschrieben, wenn jemand umschaltet, und enthält nur „hell“ oder „dunkel“. Das nennt die DSK ausdrücklich als zulässiges Beispiel.
  - Keine externen Ressourcen, kein Tracking.
- **Datenschutzbeauftragter: nicht nötig.** Es sind weniger als 20 Personen ständig mit der Verarbeitung beschäftigt (§ 38 BDSG). **Ausnahme wäre** ein KI-Chatbot, der Kundendaten verarbeitet: Er erfordert eine Datenschutz-Folgenabschätzung (DSK-Muss-Liste Nr. 11) und damit auch einen Datenschutzbeauftragten (§ 38 Abs. 1 S. 2 BDSG). Der umgesetzte Hilfe-Assistent ist regelbasiert und damit kein KI-System – die Ausnahme greift nicht.
- **Verzeichnis der Verarbeitungstätigkeiten: ja**, weil die Verarbeitung regelmäßig stattfindet (Art. 30 Abs. 5 greift nicht). Die Lockerung durch den „Omnibus IV“ ist noch nicht in Kraft. Kurzfassung:

| Verarbeitung | Betroffene | Daten | Rechtsgrundlage | Empfänger | Löschung |
|---|---|---|---|---|---|
| Auslieferung, Server-Logs | Besucher | IP, Zeit, URL, User-Agent | Art. 6 Abs. 1 lit. f | STRATO (AV) | 7 Tage |
| Benutzerkonten | Mitarbeiter, Kunden | Benutzername, Passwort-Hash, Rolle, Anmeldezeiten, Fehlversuche | lit. b, f | STRATO (AV) | Kontolöschung, spätestens Projektende |
| Kunden, Reservierungen, Abrechnung | Kunden | Stammdaten, Kontakt, Reservierungen, Preise | lit. b (Bemerkungen: f) | STRATO (AV) | Ende Kundenbeziehung, spätestens Projektende |
| E-Mail-Benachrichtigungen | Kunden | E-Mail, Name, Reservierung | lit. b | Mailserver der Projektgruppe | keine Kopien in der App |
| Änderungsprotokoll | alle Betroffenen | Aktion, Benutzer, alte/neue Werte | lit. f | STRATO (AV) | spätestens Projektende |
| Kontakt per E-Mail | Anfragende | E-Mail-Inhalt | lit. b, f | Google (Gmail) | erledigt, max. 6 Monate |
| Hilfe-Assistent (Chat) | angemeldete Benutzer | Nachricht (nur flüchtig für die Antwort), Benutzername und Zeitpunkte für die Begrenzung | lit. b, f | STRATO (AV) | Nachricht sofort, Zeitpunkte nach 1 Minute (nur im Arbeitsspeicher) |
| Pflege des Hilfe-Assistenten | Administration, Sachbearbeitung | Fragen, Antworten, Begriffe, Hinweise; im Änderungsprotokoll Benutzer und Zeitpunkt | lit. f | STRATO (AV) | Inhalte bis zum Löschen in der Pflege, Protokoll spätestens Projektende |
| Auswertung als Excel (aus dem Chat) | Kunden | Anzahl und Miettage je Monat, Quartal, Kategorie, Standort, Maschine oder Kunde (dann mit Name und Kundennummer); Umsatz nur mit Abrechnungsrecht | lit. f | STRATO (AV) | Datei wird in der App nicht gespeichert (`no-store`), Download im Änderungsprotokoll |
| Anliegen (Ticketsystem) | Kunden, Mitarbeiter | Betreff, Beschreibung, Nachrichten, Lösung/Abschlussgrund, Bezug zu Reservierung und Maschine, Bearbeiter, Kanal, Zeitpunkte | Art. 6 Abs. 1 lit. b (interne Notizen, Drossel, Protokoll: lit. f) | STRATO (AV) | 6 Monate nach dem Schließen; Rechnungsfragen und Reklamationen 6 Jahre (§ 257 HGB, § 147 AO); spätestens Projektende (zunächst manuell) |

## Technische und organisatorische Maßnahmen (Art. 32, Kurzfassung)

- **Zugriff:**
  - Vier Rollen mit Berechtigungen nach dem Prinzip der minimalen Rechte, serverseitig erzwungen (siehe [rollen-und-rechte.md](rollen-und-rechte.md)).
  - Kunden sehen nur eigene Daten (Prüfung je Datensatz).
  - Jede Ablehnung wird protokolliert.
- **Anmeldung:**
  - Passwörter nur als BCrypt-Hash.
  - Kontosperre nach 5 Fehlversuchen für 15 Minuten.
  - Sitzungen enden nach 30 Minuten Inaktivität, und Sitzungen lassen sich gezielt beenden.
- **Transport:**
  - HTTPS mit HSTS und Umleitung von http, Cookies mit `Secure`, `HttpOnly` und `SameSite=Lax`.
  - CSRF-Schutz.
  - Mails nur mit TLS.
- **Nachvollziehbarkeit:** Änderungsprotokoll mit alten und neuen Werten. Exporte werden protokolliert.
- **Datenminimierung:**
  - Keine externen Ressourcen, kein Tracking.
  - Die App speichert keine IP-Adressen.
  - E-Mail-Adressen erscheinen in den Logs nur maskiert.
  - **Ticketsystem:** Interne Notizen werden für Kunden nicht aus der Datenbank geladen (`intern = false`) und erscheinen weder in Kundenansichten noch in Kundenmails. Im Änderungsprotokoll (`audit_log`) stehen nur Metadaten (IDs, Typ, Status, Priorität, Zuständigkeit), nie Betreff, Beschreibung oder Nachrichtentexte; dasselbe gilt für geplante Ticket-E-Mails. Benutzernamen von Mitarbeitern werden Kunden nicht angezeigt. Gegen Missbrauch begrenzt der Server neue Anliegen im Arbeitsspeicher auf höchstens 10 je Kundenkonto und Stunde (`app.ticket.max-pro-stunde`).
- **Hilfe-Assistent:**
  - Regelbasiert, kein KI-Dienst, keine Daten an Dritte.
  - Speichert keine Nachrichten, weder auf dem Server noch im Browser, und schreibt keine Inhalte in Logs.
  - Gleiche Berechtigungen wie die Seiten, serverseitig geprüft. Nicht erlaubte Aktionen aus manipulierten Anfragen landen im Audit-Log.
  - Kunden bekommen nur Auskunft zu eigenen Reservierungen. Eine fremde Reservierungsnummer ergibt dieselbe Antwort wie eine, die es nicht gibt – die Nummer verrät also nichts.
  - Auswertungen nur mit `RESERVIERUNGEN_ALLE_LESEN`, Umsätze nur zusätzlich mit `ABRECHNUNG_EXPORTIEREN`. Jeder Excel-Download wird protokolliert (`EXPORTIERT`, Tabelle `auswertung`).
  - Pflege der Fragen, Begriffe und Hinweise nur mit `CHAT_PFLEGEN` (Administration, Sachbearbeitung). Jede Änderung steht mit altem und neuem Stand im Änderungsprotokoll. Gepflegte Texte erscheinen nur als Text, Links nur innerhalb der Anwendung.
  - Höchstens 30 Nachrichten je Benutzer und Minute (`app.chat.max-nachrichten-pro-minute`), Anfragen bis 4 KB, Nachrichten bis 300 Zeichen.
  - Antworten werden im Browser nur als Text eingesetzt, nie als HTML (Schutz vor Cross-Site-Scripting).
- **Betrieb:** Der Container läuft ohne root-Rechte, Fehlerseiten zeigen keine technischen Details. Excel-Exporte sind gegen Formel-Injektion geschützt und werden nicht zwischengespeichert (`no-store`).

## Hilfe-Assistent (Chat)

Umgesetzt ist ein **regelbasierter** Assistent (Entscheidung des Teams: keine KI-API, weil dafür kein Budget da ist).

- **Kein KI-System im Sinne des AI Act:** Die Antworten folgen festen, von uns geschriebenen Regeln. Deshalb gelten weder die Kennzeichnungspflicht nach Art. 50 noch die DSK-Muss-Liste Nr. 11.
- **Kein Auftragsverarbeiter und kein Drittland:** Alles läuft auf unserem Server bei STRATO.
- **Keine Speicherung:** Nachrichten werden nur für die Antwort verarbeitet. Der Verlauf steht nur im geöffneten Chatfenster und ist beim Seitenwechsel weg, es gibt keinen localStorage-Eintrag und kein Cookie (kein Fall für § 25 TDDDG).
- **Hinweis im Chatfenster:** „Automatischer Hilfe-Assistent – verbindlich sind nur Bestätigungen unserer Sachbearbeitung. Der Verlauf wird nicht gespeichert.“

### Falls später doch ein KI-Dienst angebunden wird

1. **Anbieter mit API- bzw. Business-Vertrag** wählen, kein Verbraucher-Abo. Der Vertrag zur Auftragsverarbeitung (Art. 28) muss enthalten sein, Training mit den Eingaben muss ausgeschlossen sein.
2. **Speicherdauer beim Anbieter möglichst kurz halten** (Zero Data Retention bzw. `store=false`) und eine EU-Verarbeitung prüfen.
3. **Nur über den eigenen Server anbinden:** Kein Anbieter-Skript im Browser, der API-Schlüssel bleibt auf dem Server, der Anbieter bekommt keine IP-Adressen oder Cookies der Nutzer.
4. **Keine Kundendaten an den KI-Dienst**, sonst sind eine Folgenabschätzung und ein Datenschutzbeauftragter Pflicht.
5. **EU AI Act Art. 50 (gilt seit 2.8.2026):** Im Chatfenster **vor der ersten Eingabe** sichtbar darauf hinweisen, dass ein KI-System antwortet, und KI-Texte maschinenlesbar kennzeichnen.
6. **Datenschutzerklärung erweitern:** Anbieter als Empfänger mit Anschrift, Drittland und Garantie (z. B. Data Privacy Framework, auf dataprivacyframework.gov prüfen), Speicherdauer beim Anbieter.

## Checkliste vor dem Start: „Mit Google anmelden“

1. **OpenID Connect mit serverseitiger Weiterleitung**, keine Google-Skripte auf der Seite. Dann ist keine Einwilligung nötig, und es entsteht keine gemeinsame Verantwortung mit Google.
2. **Technik:**
   - Nur die Bereiche (Scopes) `openid email` anfordern.
   - Konten über `sub` verknüpfen, nicht über die E-Mail.
   - Nur verknüpfen, wenn `email_verified` wahr ist.
   - Im ID-Token `iss`, `aud`, `exp` und `nonce` prüfen, dazu den `state`-Parameter.
   - Nur bestehende Kundenkonten verknüpfen, keine Selbstregistrierung über Google.
3. **Google ist eigenständig Verantwortlicher**, kein Auftragsverarbeiter. Ein Vertrag zur Auftragsverarbeitung ist deshalb nicht nötig.
4. **Google Cloud Console:**
   - Der Zustimmungsbildschirm braucht einen Link zur Datenschutzerklärung auf der verifizierten Domain.
   - Die Startseite muss öffentlich sein und die App beschreiben. **Achtung:** Heute leitet `/` ohne Anmeldung auf `/anmelden` um, dafür braucht es dann eine öffentliche Startseite.
   - Für externe Nutzer ist eine Markenprüfung nötig.
5. Verarbeitungsverzeichnis oben ergänzen, dann `DATENSCHUTZ_GOOGLE_ANMELDUNG=true` setzen.

## Quellen (Auswahl)

- DSK, Orientierungshilfe Digitale Dienste, Version 1.2 (Rn. 76–83: Cookies und localStorage): https://datenschutzkonferenz-online.de/media/oh/OH_Digitale_Dienste.pdf
- § 25 TDDDG: https://www.gesetze-im-internet.de/ttdsg/__25.html · § 38 BDSG: https://www.gesetze-im-internet.de/bdsg_2018/__38.html
- DSK, Liste der Verarbeitungen mit Pflicht zur Folgenabschätzung, Nr. 11 (KI im Kundenkontakt): https://www.datenschutz-berlin.de/fileadmin/user_upload/pdf/dokumente/2018-BlnBDI_DSFA-nicht-oeffentlich.pdf
- DSK, Orientierungshilfe „KI und Datenschutz“ (6.5.2024): https://www.datenschutz-bayern.de/dsbk-ent/DSK_OH_KI_und_Datenschutz.pdf
- EU AI Act Art. 50: https://artificialintelligenceact.eu/article/50/ · Leitlinien der Kommission: https://digital-strategy.ec.europa.eu/en/library/guidelines-transparency-obligations-providers-and-deployers-ai-systems
- LDI NRW: https://www.ldi.nrw.de · STRATO Impressum und Datenschutz: https://www.strato.de/impressum/ · https://www.strato.de/datenschutz/
- Data Privacy Framework, Teilnehmerliste: https://www.dataprivacyframework.gov/list · Google Datenschutzerklärung: https://policies.google.com/privacy?hl=de
- Google OpenID Connect: https://developers.google.com/identity/openid-connect/openid-connect
- Docker-Logs, keine Rotation als Standard: https://docs.docker.com/engine/logging/drivers/json-file/
