# Konzept: Ticketsystem (Stufe 1 / MVP)

User Story 17 in `user_stories.md`. Stand: Dezember 2026.

## Entscheidungen

| # | Thema | Entscheidung |
|---|---|---|
| 1 | Zielgruppe | Hybrid **mit Login**: Kunden melden eigene Anliegen, Mitarbeiter bearbeiten alles und legen interne Vorgänge an. **Kein öffentliches Formular** ohne Anmeldung. |
| 2 | Begriffe | Code und Datenbank: `ticket`. Kundenoberfläche: „**Anliegen**“ („Anliegen melden“, „Meine Anliegen“, „Anliegen Nr. 12“). Mitarbeiteroberfläche: „**Ticket**“ („Tickets“, „Ticket Nr. 12“). |
| 3 | Nummer | Datenbank-ID ohne Präfix, angezeigt als „Anliegen Nr. 12“ bzw. „Ticket Nr. 12“ – weder „#12“ (Reservierung) noch „T-12“ (Inventarnummernmuster im Chat). |
| 4 | Vorgangsarten | 5 Kundentypen und 2 interne Typen. Verlängerung, Abholung und Lieferung sind keine Tickettypen. |
| 5 | Buchhaltung | Im MVP **kein Zugriff** auf Tickets (403 mit Audit-Eintrag). |
| 6 | Status | 5 Status (`NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE`, `GELOEST`, `GESCHLOSSEN`). Schließen von Hand, kein automatisches Schließen. |
| 7 | Scheduler | Keiner. Kein `@Scheduled`/`@EnableScheduling`. Wartezeiten werden bei der Anzeige berechnet. |
| 8 | Benachrichtigungen | Für Mitarbeiter nur in der Anwendung (Startseite, Liste), keine Mitarbeiter-Mails. **Hinweis zu Kunden-Mails (Teil D):** Der E-Mail-Versand an Kunden für Ticket-Ereignisse ist auf Wunsch des Teams zunächst zurückgestellt, bis der Mailversand auf dem Server bereinigt ist. |
| 9 | Anhänge und Fotos | Nicht im MVP (geplant für Stufe 2). |
| 10 | Navigation | Kunde: neuer Menüpunkt „Meine Anliegen“ (5 Einträge). Mitarbeiter: **kein** neunter Menüpunkt; Einstieg über Startseite, Reservierungsdetail und Maschinenliste/-historie. |
| 11 | Maschinenstatus | Keine automatische Änderung durch Tickets; Anzeige des Status mit Link zum Maschinenformular, Löschsperre (409) bei vorhandenen Tickets. |
| 12 | Löschfrist | 6 Monate nach dem Schließen; Rechnungsfragen und Reklamationen 6 Jahre (Handelsbrief, § 257 HGB, § 147 AO); im Projekt spätestens zum Projektende (zunächst manuell). |
| 13 | Fremde Tickets | **403 mit Audit-Eintrag** (`ZUGRIFF_VERWEIGERT`), nicht vorhandene **404**. |
| 14 | Fristen / SLA | Nicht im MVP. Anzeige der Wartezeit („seit 3 Tagen“), Sortierung der Arbeitsliste nach Priorität und Alter. |
| 15 | Problem- und Change-Management | Nicht im MVP (Stufe 4). |
| 16 | Story | User Story 17 für das gesamte MVP. |
| 17 | Notfallhinweis | Bei Störung und Schaden: Hinweis auf Notruf 112 sowie Verweis auf die Telefonnummer aus dem Impressum (`th:replace="~{impressum :: telefon}"`). |

## Vorgangsarten (`model/TicketTyp`)

| Konstante | Anzeigename | Wer legt an | Bezug | Prioritätsfragen |
|---|---|---|---|---|
| `STOERUNG` | Störung / Ausfall | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `SCHADEN` | Schaden | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `REKLAMATION` | Reklamation | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `RECHNUNG` | Rechnungsfrage | Kunde, Mitarbeiter | optional | nein |
| `FRAGE` | Allgemeine Frage | Kunde, Mitarbeiter | optional | nein |
| `RUECKGABE` | Rückgabe-Abweichung | **nur Mitarbeiter** | **Reservierung Pflicht** (`BESTAETIGT`); Kunde und Maschine aus Reservierung | nein |
| `WERKSTATT` | Werkstattauftrag | **nur Mitarbeiter** | **Maschine Pflicht**, kein Kunde, keine Reservierung | nein |

- Ein `RUECKGABE`-Ticket gehört zum Kunden der Reservierung und ist für ihn unter „Meine Anliegen“ sichtbar – jedoch ohne interne Notizen (Transparenz nach Art. 15 DSGVO).
- Ein `WERKSTATT`-Ticket hat keinen Kundenbezug und ist nur für Mitarbeiter mit Ticketrecht sichtbar.
- Den Kanal (`PORTAL`, `ASSISTENT`, `TELEFON`, `INTERN`) bestimmt immer der Server anhand der Rolle, der Vorgangsart und des optionalen Parameters `kanal=ASSISTENT`; andere Werte werden verworfen.

## Lebenszyklus (`model/TicketStatus`)

| Konstante | Mitarbeitersicht | Kundensicht | offen? |
|---|---|---|---|
| `NEU` | Neu | Eingegangen | ja |
| `IN_BEARBEITUNG` | In Bearbeitung | In Bearbeitung | ja |
| `WARTET_AUF_KUNDE` | Wartet auf Kunde | Wartet auf Ihre Antwort | ja |
| `GELOEST` | Gelöst | Gelöst – bitte prüfen | nein (wieder zu öffnen) |
| `GESCHLOSSEN` | Geschlossen | Abgeschlossen | nein, schreibgeschützt |

```
                 Übernehmen / Zuweisen / erste Antwort
   anlegen ──> NEU ─────────────────────────────────> IN_BEARBEITUNG <──────────────┐
                │                                     │      ▲                       │
                │                  Antwort mit „warten“│      │ Kunde antwortet       │ Wieder öffnen
                │                                     ▼      │                       │ (Kunde oder Mitarbeiter,
                │                               WARTET_AUF_KUNDE                     │  mit Pflichttext)
                │                                     │                              │
                │      Als gelöst markieren (Lösungstext Pflicht) – aus NEU, IN_BEARBEITUNG, WARTET_AUF_KUNDE
                └──────────────────────────────────────────────────────────────> GELOEST
                                                                                    │ Schließen
   Direkt schließen (Abschlussgrund Pflicht, z. B. Duplikat) – aus jedem offenen    ▼
   Status ────────────────────────────────────────────────────────────────────> GESCHLOSSEN (schreibgeschützt)
```

- Jede Zustandsänderung sperrt die Ticketzeile mit `SELECT … FOR UPDATE` (`TicketRepository.findeUndSperre`). Unzulässige Übergänge oder parallele Übernahmen antworten mit HTTP **409** und deutscher Meldung.
- Nachrichten und interne Notizen sind unveränderlich (kein Bearbeiten, kein Löschen) und dienen Kunden wie Vermieter als Nachweis der Mängelanzeige (§ 536c BGB).
- Beim Wiederöffnen aus `GELOEST` wird `geloest_am` auf `NULL` zurückgesetzt; der Pflichttext wird beim Kunden als öffentliche Nachricht, beim Mitarbeiter als interne Notiz gespeichert.

## Priorität (`model/TicketPrioritaet`)

| Konstante | Anzeigename | Bedeutung |
|---|---|---|
| `KRITISCH` | Kritisch (P1) | Gefahr für Personen oder Sachen |
| `HOCH` | Hoch (P2) | Maschine im Einsatz und funktioniert nicht |
| `NORMAL` | Normal (P3) | übliche Meldung zu einer Maschine, Rückgabe-Abweichung, Werkstattauftrag |
| `NIEDRIG` | Niedrig (P4) | Rechnungsfrage, allgemeine Frage |

Kunden wählen nie eine Priorität direkt, sondern beantworten bei `STOERUNG`, `SCHADEN` und `REKLAMATION` zwei Ja/Nein-Fragen (`maschineSteht`, `gefahr`, Vorauswahl „Nein“). `TicketPrioritaet.berechne(...)` ermittelt auf dem Server die Priorität. Mitarbeiter können die Priorität beim Anlegen vorbelegen und solange das Ticket offen ist jederzeit anpassen. Kunden sehen weder Priorität noch Kanal noch Benutzernamen von Mitarbeitern.

## Datenmodell (Migration `007_ticketsystem.sql`)

| Tabelle | Zweck und wichtige Constraints |
|---|---|
| `ticket` | Stammdaten des Vorgangs: `id`, `typ`, `status`, `prioritaet`, `kanal`, `betreff` (150), `beschreibung` (2000), `kunde_id`, `reservierung_id`, `maschine_id`, `erstellt_von_id`, `zustaendig_id`, `loesung` (2000), `erstellt_am`, `geaendert_am`, `geloest_am`, `geschlossen_am`. Datenbank-`CHECK`-Regeln sichern Enum-Werte, nicht-leere Pflichttexte, `WERKSTATT` ohne Kunde/Reservierung mit Maschine, `RUECKGABE` mit Reservierung sowie Pflichtlösung und Zeitstempel bei `GELOEST`/`GESCHLOSSEN`. Teilindex `ix_ticket_offen` für offene Tickets plus Fremdschlüssel-Indizes. |
| `ticket_nachricht` | Unveränderlicher Verlauf je Ticket: `id`, `ticket_id` (`ON DELETE CASCADE`), `verfasser_id`, `text` (2000, nicht leer), `intern` (`BOOLEAN`, Standard `FALSE`), `erstellt_am`. Index `ix_ticket_nachricht_ticket (ticket_id, erstellt_am)`. |

**Vor dem Einspielen auf dem Server:** `db/migrationen/007_ticketsystem.sql` einmalig als Schema-Besitzer (`fynn`) ausführen, bevor die neue Anwendungsversion startet (`ddl-auto=none`). Das Skript ist idempotent und vergibt automatisch Rechte an `maschinenverleih_app`, falls die Rolle existiert.

## Rechte und Sicherheit

- Drei neue Berechtigungen in `model/Berechtigung.java`: `TICKETS_EIGENE` (nur `KUNDE`), `TICKETS_ALLE_LESEN` und `TICKETS_ALLE_BEARBEITEN` (`ADMINISTRATOR` und `SACHBEARBEITUNG`).
- Der Administrator erhält `TICKETS_EIGENE` bewusst **nicht** (Ausschlussmenge in `Rolle.java`), die Buchhaltung hat keinerlei Ticketrechte.
- **Dreifache Durchsetzung:**
  1. URL-Regeln in `SecurityConfig.java` (Mitarbeiter-POST-Aktionen vor allgemeinen `/tickets/**`-Regeln).
  2. `@PreAuthorize` an allen Methoden im `TicketService`.
  3. Datensatzprüfung in `ZugriffsPruefung` (eigene Kunden-ID, eigene Reservierung, Verbot interner Typen für Kunden → 403 + genau ein `ZUGRIFF_VERWEIGERT`-Eintrag im Audit-Log).
- **Trennung interner Notizen:** Für Kunden ruft der Service ausschließlich `TicketNachrichtRepository.oeffentlicheZuTicket` (`WHERE intern = false`) auf – interne Notizen werden gar nicht erst aus der Datenbank geladen. `TicketResponse.von(ticket, false)` blendet außerdem Mitarbeiter-Benutzernamen („Antwort der Sachbearbeitung“, bei vom Mitarbeiter erfassten Meldungen „Erfasst von der Sachbearbeitung“), Priorität, Kanal und Maschinenstatus aus. Die Lösungsbox erscheint nur bei gelösten und geschlossenen Tickets – nach dem Wiederöffnen ist die alte Lösung überholt und wird nicht mehr angezeigt.
- **Spamschutz ohne CAPTCHA:** `TicketDrossel` begrenzt Kundenkonten im Arbeitsspeicher auf höchstens 10 neue Anliegen pro Stunde (`app.ticket.max-pro-stunde`).
- **Hilfe-Assistent (Teil F):** Zwei neue Lese-/Verweis-Handler (`TicketMeldenHandler`, `TicketsHandler`) sowie ein Link bei unverstandenen Kundenfragen (`/tickets/neu?kanal=ASSISTENT`). Der Grundsatz „der Assistent ändert und speichert nichts“ gilt unverändert.

## Oberfläche und Barrierefreiheit (WCAG 2.2 AA)

- **Seiten:** Typauswahl (`/tickets/neu`), Meldeformular (`/tickets/neu?typ=…`), Liste (`/tickets` mit Arbeitslisten-Ansichten `offen`, `meine`, `unzugewiesen`, `wartet`, `alle` für Mitarbeiter bzw. getrennt nach offen und abgeschlossen für Kunden) sowie Detailseite (`/tickets/{id}`).
- **Kontexteinstiege:** Startseite (Arbeitsliste für Sachbearbeitung/Admin, Rückfrage-Hinweis für Kunden), Reservierungsdetail (kontextbezogene Meldelinks, „Rückgabe-Abweichung erfassen“ bei bestätigter Reservierung, zugehörige Ticketliste) sowie Maschinenliste und -historie („Werkstattauftrag anlegen“).
- **Barrierefreiheit:**
  - Alle Status- und Prioritätsplaketten nutzen geprüfte Farbvariablen als Text-Plaketten (nie nur Farbe) im Hell- und Dunkelmodus sowie bei `prefers-contrast: more` und `forced-colors: active`.
  - Formulare mit Servervalidierung (`novalidate`), fokussierter Fehlerliste mit Sprunglinks, `fieldset`/`legend` für die Ja/Nein-Prioritätsfragen, `aria-describedby` und `aria-invalid`.
  - Rückfrage-Dialog (`<dialog id="rueckfrage">`) vor dem endgültigen Schließen eines Tickets; Flash-Fehlermeldungen erhalten beim Laden Fokus (`tabindex="-1" data-fokus`), falls keine Formular-Fehlerliste auf der Seite steht.
  - Kopfzeile: Kunden haben mit „Meine Anliegen“ 5 Einträge ohne Umbruch ab Desktopbreite; die Mitarbeiter-Kopfzeile bleibt bei maximal 8 Einträgen (1241–1280 px ohne waagrechtes Scrollen).
  - **Prüfergebnis (WCAG 2.2 AA):** Geprüft über alle 12 Prüfpunkte der Spezifikation (24 Seitenzustände je Hell- und Dunkelmodus) mit **axe-core 4.14.1** (`wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa`, `best-practice`; 141 Läufe inkl. 1280 px, 640 px / 200 % Zoom, 320 px / 400 % Zoom ohne waagrechtes Scrollen, erhöhtem Kontrast und geöffnetem Chatfenster → **0 Verstöße**), **Lighthouse 12.8.2** (52 Läufe in Hell- und Dunkelmodus → durchgängig **Barrierefreiheit 100** und **Best Practices 100**), eigener Kontrastprüfung (Textkontrast min. 5,46 : 1 hell / 5,89 : 1 dunkel, Rahmenkontrast ≥ 3 : 1) sowie Tastatur-, Fokus-, Dialog- und `forced-colors`-Prüfungen.

## Datenschutz

- **Rechtsgrundlage:** Art. 6 Abs. 1 lit. b DSGVO für Kundenanliegen zur Vertragsdurchführung (Mängelanzeige nach § 536c BGB, Rückfragen, Abrechnung); Art. 6 Abs. 1 lit. f DSGVO für interne Notizen, Werkstattvorgänge, Änderungsprotokoll und Ratenbegrenzung.
- **Datenminimierung im Audit-Log:** `TicketProtokoll` und `TicketNachrichtProtokoll` speichern nur IDs, Typ, Status, Priorität, Zuständigkeit und `intern`-Kennzeichen – niemals Betreff, Beschreibung, Lösung oder Nachrichtentexte.
- **Löschfristen:** 6 Monate nach Schließen; Rechnungsfragen und Reklamationen 6 Jahre (§ 257 HGB, § 147 AO); spätestens zum Ende der Projektarbeit.
- **Datenschutzerklärung (`/datenschutz`):** Neuer Abschnitt „Anliegen an den Kundenservice (Ticketsystem)“, gesteuert über `app.datenschutz.tickets` (`DATENSCHUTZ_TICKETS`, Standard `false`), damit die Erklärung erst bei Freischaltung auf dem Server erscheint (ohne Versprechen eines E-Mail-Versands, solange Teil D zurückgestellt ist).

## Tests

- `model/TicketModellTest`: Prioritätsberechnung, Statusübergänge, Kundensicht-Bezeichnungen, DTO-Filterung für Kunden vs. Mitarbeiter, Freitextfreiheit der Protokoll-Records.
- `model/RolleTest`: Zuordnung der drei Ticketrechte, Ausschluss von `TICKETS_EIGENE` beim Administrator, keine Ticketrechte für die Buchhaltung.
- `web/TicketDrosselTest`: Stundengrenze je Kundenkonto im Arbeitsspeicher.
- `security/RechteMatrixIntegrationTest`: 6 neue `/tickets`-Zeilen über alle 4 Rollen sowie alle 9 Ticket-POST-Endpunkte gegen die Buchhaltung (403 + Audit, Datenbank unverändert).
- `security/TicketIntegrationTest`: Anlegen, Sichtbarkeit zwischen Kunden, Schutz vor fremden Kunden/Reservierungen und internen Typen (403 + Audit), Pflichtbezüge (`RUECKGABE`, `WERKSTATT`), Priorität & Kanal serverseitig, Trennung interner Notizen und Mitarbeiter-Benutzernamen, tabellarischer Test aller Statusübergänge inkl. 409 bei `GESCHLOSSEN` und Doppelübernahme, Zuweisungsprüfung, Audit-Log ohne Freitexte, Löschsperre an Maschinen, Drossel.
- `web/DatenschutzIntegrationTest`: Sichtbarkeit des Ticket-Abschnitts mit und ohne `app.datenschutz.tickets`.
- `chat/AbsichtsErkennungTest` & `chat/ChatDatenIntegrationTest`: Erkennung von Störungsmeldungen und Anliegen-Fragen, Kollisionsfreiheit zu Reservierungsnummern (`#12` vs. `Anliegen Nr. 12`), Rollenprüfung im Hilfe-Assistenten.

## Ausbaustufen (nicht im MVP)

| Stufe | Geplanter Umfang |
|---|---|
| **Nachziehen aus MVP** | Teil D: E-Mail-Benachrichtigungen an Kunden bei Eingang, Antwort, Lösung und direktem Schließen (ohne Nachrichtentexte), sobald der Mailversand auf dem Server stabil eingerichtet ist. |
| **Stufe 2 – Betrieb** | Scheduler, automatisches Schließen nach 7 Tagen in `GELOEST`, Erinnerungen, SLA-Fristen mit Geschäftszeitenkalender und Eskalation, Status „Wartet auf Dritte“, Datei-/Fotoanhänge nach OWASP-Regeln, Gruppenpostfach-Benachrichtigung für Mitarbeiter, Textbausteine, pflegbare Kategorien, weitere Typen (Diebstahl/Verlust, Datenschutzanfrage, App-Fehler), Auskunftsexport, automatische Löschung. |
| **Stufe 3 – Werkstatt** | Automatische Wartungs- und Prüftickets aus Intervallen und Betriebsstunden (UVV, DGUV V3), digitales Rückgabeprotokoll, Kosten- und Weiterberechnung, Ersatzgeräte-Ablauf, Ausfallhistorie je Maschine für US 3, Lesezugriff der Buchhaltung auf abrechnungsrelevante Vorgänge. |
| **Stufe 4 – ITIL** | Problem-Management (bekannter Fehler → FAQ-Eintrag), Change-Management light mit Admin-Freigabe, Zufriedenheitsabfrage, Tickets verknüpfen/zusammenführen, QR-Code an der Maschine. |
