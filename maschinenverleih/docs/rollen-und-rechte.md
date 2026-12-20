# Rollen- und Rechtekonzept

Stand: Dezember 2026. Ersetzt das alte Konzept mit zwei Rollen (Kunde / Verwaltung).

## Grundidee

- **Berechtigungsbasiert (RBAC):** Der Code prüft nie „ist das Rolle X?“, sondern „hat der Benutzer Berechtigung Y?“.
  Die Rollen sind nur benannte Bündel von Berechtigungen (`model/Rolle.java`, `model/Berechtigung.java`).
  Eine neue Rolle braucht deshalb nur einen Eintrag im Enum, keine Änderungen an Controllern.
- **Least Privilege / Need-to-know:** Jede Rolle bekommt nur die Rechte, die sie für ihre Arbeit braucht.
- **Serverseitig erzwungen**, an drei Stellen:
  1. URL-Regeln in `config/SecurityConfig.java` (`hasAuthority`, getrennt nach GET/POST).
  2. `@PreAuthorize` an den Services (`BenutzerVerwaltungService`, `AbrechnungService`). Das greift auch dann,
     wenn später jemand einen neuen Controller vergisst abzusichern.
  3. Prüfung pro Datensatz in `security/ZugriffsPruefung.java` (IDOR-Schutz: Kunde A kann die Reservierung von
     Kunde B nicht über die ID in der Adresse öffnen).

  Das Ausblenden von Knöpfen im HTML ist nur Komfort, kein Schutz.
- **Jede Ablehnung wird protokolliert** (HTTP 403 und Audit-Eintrag `ZUGRIFF_VERWEIGERT`).

## Die vier Rollen

| Rolle | Wer? | Aufgabe |
|---|---|---|
| **Administrator** | IT / Geschäftsleitung | alles Fachliche (inkl. Tickets), außerdem als einzige Rolle Benutzer & Rollen und REST-API |
| **Sachbearbeitung** | Mitarbeiter am Schalter / Telefon | Tagesgeschäft: **Kundenanfragen bestätigen oder ablehnen**, Anliegen und interne Tickets bearbeiten, für Kunden buchen, Maschinen und Kunden pflegen, Änderungshistorie |
| **Buchhaltung** | Rechnungswesen | liest Reservierungen und Stammdaten für die Abrechnung (kein Zugriff auf Historie und Tickets), ändert nichts, exportiert Abrechnung als Excel |
| **Kunde** | Mieter (Selbstbedienung) | Reservierungen für sich anfragen, eigene Reservierungen und Kundendaten, Anliegen zu eigenen Reservierungen melden |

Die Buchhaltung bekommt bewusst **keinen** Zugriff auf das Audit-Log (Änderungshistorie). Das ist eine Vorgabe der
Fachseite: Die Historie dient der Nachvollziehbarkeit von Änderungen (GoBD) und gehört zur Sachbearbeitung und
Administration.

Der Administrator hat **keine** Kundenrechte (`RESERVIERUNGEN_EIGENE`, `EIGENE_KUNDENDATEN`, `TICKETS_EIGENE`), weil ein
Mitarbeiterkonto nie an einen Kunden gebunden ist. Das stellen sowohl die Datenbank als auch ein Test sicher.

## Berechtigungsmatrix

| Berechtigung | Admin | Sachbearbeitung | Buchhaltung | Kunde |
|---|:-:|:-:|:-:|:-:|
| `STAMMDATEN_LESEN`: Maschinen- und Kundenliste | ✔ | ✔ | ✔ | – |
| `STAMMDATEN_BEARBEITEN`: anlegen, ändern, löschen, Excel-Import | ✔ | ✔ | – | – |
| `HISTORIE_LESEN`: Änderungshistorie (Audit-Log) | ✔ | ✔ | – | – |
| `RESERVIERUNGEN_ALLE_LESEN` | ✔ | ✔ | ✔ | – |
| `RESERVIERUNGEN_ALLE_BEARBEITEN`: für jeden Kunden buchen / stornieren | ✔ | ✔ | – | – |
| `RESERVIERUNGEN_FREIGEBEN`: Kundenanfragen bestätigen / ablehnen | ✔ | ✔ | – | – |
| `RESERVIERUNGEN_EIGENE`: nur eigene sehen, anfragen, zurückziehen / stornieren | – | – | – | ✔ |
| `EIGENE_KUNDENDATEN`: „Meine Daten“ | – | – | – | ✔ |
| `ABRECHNUNG_EXPORTIEREN` | ✔ | – | ✔ | – |
| `BENUTZER_VERWALTEN` | ✔ | – | – | – |
| `API_NUTZEN`: REST-API und Swagger | ✔ | – | – | – |
| `CHAT_PFLEGEN`: Hilfe-Assistent pflegen (häufige Fragen, eigene Begriffe, befristete Hinweise) | ✔ | ✔ | – | – |
| `TICKETS_ALLE_LESEN`: alle Kundenanliegen und internen Tickets einsehen | ✔ | ✔ | – | – |
| `TICKETS_ALLE_BEARBEITEN`: Tickets anlegen, übernehmen, zuweisen, beantworten, interne Notizen, lösen, schließen | ✔ | ✔ | – | – |
| `TICKETS_EIGENE`: eigene Anliegen melden, einsehen, beantworten und wieder öffnen | – | – | – | ✔ |

## Seiten je Rolle (HTTP-Status)

Diese Tabelle wird so in `RechteMatrixIntegrationTest` geprüft: jede Rolle gegen jede Adresse, mit echter
Security-Filterkette und Datenbank.

| Adresse | Admin | Sachb. | Buchh. | Kunde |
|---|:-:|:-:|:-:|:-:|
| `/`, `/konto/passwort` | 200 | 200 | 200 | 200 |
| `/suche`, `/reservieren` | 200 | 200 | 403 | 200 |
| `/reservierungen` | 200 (alle) | 200 (alle) | 200 (alle, nur lesen) | 200 (eigene) |
| `/reservierungen/{fremde id}` | 200 | 200 | 200 | 403 |
| `/maschinen`, `/kunden` | 200 | 200 | 200 | 403 |
| `/maschinen/neu`, `…/bearbeiten`, `…/import`, `/kunden/neu` | 200 | 200 | 403 | 403 |
| `/maschinen/{id}/historie` | 200 | 200 | 403 | 403 |
| `/abrechnung` | 200 | 403 | 200 | 403 |
| `/auswertung/export` (Excel aus dem Hilfe-Assistenten; Umsatz nur mit `ABRECHNUNG_EXPORTIEREN`) | 200 | 200 | 200 | 403 |
| `/assistent` (Pflege des Hilfe-Assistenten) und Unterseiten | 200 | 200 | 403 | 403 |
| `/benutzer` | 200 | 403 | 403 | 403 |
| `/api/**`, Swagger | 200 | 403 | 403 | 403 |
| `/meine-daten` | 403 | 403 | 403 | 200 |
| `/tickets`, `/tickets/neu`, `/tickets/neu?typ=STOERUNG` | 200 | 200 | 403 | 200 |
| `/tickets/neu?typ=STOERUNG&reservierung={fremde id}` | 200 | 200 | 403 | 403 |
| `/tickets/neu?typ=WERKSTATT&maschine={id}` | 200 | 200 | 403 | 403 |
| `/tickets/{fremde id}` | 200 | 200 | 403 | 403 |
| POST `/reservierungen/{id}/bestaetigen`, `…/ablehnen` | erlaubt | erlaubt | 403 | 403 |
| POST `/tickets`, `/tickets/{id}/antwort`, `…/wiedereroeffnen` | erlaubt | erlaubt (eigene: Kunde) | 403 | erlaubt (nur eigene) |
| POST `/tickets/{id}/notiz`, `…/uebernehmen`, `…/zuweisen`, `…/prioritaet`, `…/loesen`, `…/schliessen` | erlaubt | erlaubt | 403 | 403 |

## Freigabe von Kundenanfragen (Aufgabe der Sachbearbeitung)

Bucht ein **Mitarbeiter** für einen Kunden (Telefon, Schalter, REST-API), ist die Reservierung sofort verbindlich.
Bucht ein **Kunde** selbst, stellt er eine **Anfrage**, über die die Sachbearbeitung entscheidet:

```
Kunde fragt an ──> ANGEFRAGT ──(Sachbearbeitung bestätigt)───────────> BESTÄTIGT ──> (STORNIERT)
                       │  └───(Sachbearbeitung lehnt ab, mit Begründung)──> ABGELEHNT
                       └──(Kunde zieht zurück)──> STORNIERT
Mitarbeiter bucht ─────────────────────────────────────────────────────> BESTÄTIGT
```

- **Vorgemerkt:** Eine Anfrage blockiert die Maschine im Zeitraum sofort. Kein zweiter Kunde kann denselben Zeitraum
  anfragen. Abgelehnt oder zurückgezogen, ist die Maschine wieder frei.
- **Arbeitsliste:** Auf der Startseite der Sachbearbeitung steht „N offene Anfragen warten auf Ihre Freigabe“. Der
  Hinweis führt zur Reservierungsliste mit dem Filter „Angefragt“. Auf der Detailseite stehen „Anfrage bestätigen“
  und „Anfrage ablehnen“; zum Ablehnen ist eine **Begründung Pflicht** (höchstens 500 Zeichen).
- **Der Kunde wird informiert:** Er bekommt per E-Mail eine Eingangsbestätigung, danach die Reservierungsbestätigung
  oder die Ablehnung mit Begründung. Online sieht er den Status und die Begründung, und eine offene Anfrage kann er
  selbst zurückziehen.
- **Geprüft wird serverseitig:**
  - URL-Regel und `@PreAuthorize("hasAuthority('RESERVIERUNGEN_FREIGEBEN')")` am Service.
  - Nur offene Anfragen können entschieden werden.
  - Eine Anfrage mit Mietbeginn in der Vergangenheit oder für eine Maschine in Wartung wird nicht bestätigt.
  - Mitarbeiter können eine offene Anfrage nicht kommentarlos stornieren, sie müssen sie mit Begründung ablehnen.
  - Gleichzeitige Änderungen (z. B. Kunde zieht zurück, während die Sachbearbeitung bestätigt) verhindert eine
    Zeilensperre (`SELECT … FOR UPDATE`).
- **Nachvollziehbar:** Wer wann bestätigt oder abgelehnt hat, steht im Audit-Log.
- **Abrechnung:** Berechnet werden weiterhin nur bestätigte Reservierungen.

Abweichung von User Story 1 („direkt reservieren“, „verbindlich gespeichert“): Für Kunden ist die Buchung jetzt
erst nach der Freigabe verbindlich. Mitarbeiterbuchungen bleiben sofort verbindlich.

## Schutzregeln in der Benutzerverwaltung

- Der **letzte aktive Administrator** kann weder deaktiviert noch einer anderen Rolle zugeordnet werden. So kann
  sich niemand aussperren. Die Prüfung sperrt die Datenzeilen (`SELECT … FOR UPDATE`), damit zwei gleichzeitige
  Änderungen das nicht umgehen können.
- Kundenkonten müssen mit einem Kunden verknüpft sein, Mitarbeiterkonten dürfen es nicht sein. Das prüfen der
  Service und die Datenbank (`CHECK`-Constraint).
- Eine Sachbearbeitung kann sich auch mit selbst gebauten Anfragen keine Administratorrechte geben (Test vorhanden).

## Abrechnungsexport (Buchhaltung)

Seite `/abrechnung`: Zeitraum wählen (Schnellauswahl: letzter Monat, dieser Monat, dieses Jahr), Vorschau ansehen,
Excel herunterladen.

- **Leistungszeitraum:** Eine Reservierung über das Monatsende zählt in jedem Monat nur mit ihren Tagen darin.
  Beispiel: 29.10.–03.11. ergibt im November 3 Tage.
- **Vereinbarter Preis (Preis-Snapshot):** Jede Reservierung speichert den Tagesmietpreis zum Zeitpunkt der Buchung
  (`reservierung.tagesmietpreis`). Eine spätere Preisänderung an der Maschine ändert alte Buchungen und Abrechnungen
  nicht mehr. Vorher wurde der Preis immer live aus der Maschine gelesen, eine Preiserhöhung hätte also rückwirkend
  alle alten Reservierungen verteuert.
- **Netto + 19 % MwSt.:** Die Preise auf der Website sind „zzgl. MwSt.“.
- Nur **bestätigte** Reservierungen werden berechnet. Stornierte stehen zur Kontrolle auf einem eigenen Blatt.
- Der Zeitraum darf höchstens 366 Tage lang sein.

Die Excel-Datei hat vier Blätter: **Positionen**, **Summen je Kunde**, **Auslastung je Maschine** und
**Stornierungen**.

- Die Summenzeilen sind echte `SUMME`-Formeln, die Buchhaltung kann also in Excel weiterrechnen.
- Texte (Firmennamen usw.) werden immer als Text geschrieben, nie als Formel. Das schützt vor Formel-Injektion,
  z. B. bei einem Firmennamen, der mit `=` beginnt.
- Jeder Export wird im Audit-Log protokolliert (`EXPORTIERT`: wer, wann, welcher Zeitraum).
- Der Download wird nicht im Browser-Cache gespeichert (`Cache-Control: no-store`).

## Datenbank-Migration

`db/migrationen/004_rollen_und_preis.sql`, idempotent (kann mehrfach laufen):

- Rolle `VERWALTUNG` wird zu `ADMINISTRATOR`. Bestehende Konten behalten damit alle Rechte.
- Neue erlaubte Rollen: `ADMINISTRATOR`, `SACHBEARBEITUNG`, `BUCHHALTUNG`, `KUNDE`.
- Neue Spalte `reservierung.tagesmietpreis`, für alte Reservierungen aus dem aktuellen Maschinenpreis befüllt.
- Index auf `reservierung (von, bis)` für die Zeitraumabfrage.
- Audit-Aktion `EXPORTIERT` wird erlaubt.

`db/migrationen/005_reservierung_freigabe.sql`, ebenfalls idempotent:

- Neuer Reservierungsstatus `ABGELEHNT` (`ANGEFRAGT` war im Schema schon erlaubt).
- Neue Spalte `reservierung.ablehnungsgrund` (`VARCHAR(500)`). Eine `CHECK`-Regel stellt sicher: Abgelehnt immer mit
  Begründung, alle anderen Status ohne.
- Teilindex für die offenen Anfragen.

`db/migrationen/007_ticketsystem.sql`, ebenfalls idempotent:

- Tabellen `ticket` und `ticket_nachricht` mit `CHECK`-Regeln für Vorgangsarten, Status, Prioritäten, Kanäle und Pflichtbezüge (`WERKSTATT`, `RUECKGABE`) sowie Teilindex auf offene Tickets.

**Alle Migrationen müssen der Reihe nach vor dem Start der neuen Version auf dem Server laufen.**

## Tests

| Test | Prüft |
|---|---|
| `model/RolleTest` | Rechte je Rolle als Tabelle, Admin ohne Kundenrechte (inkl. `TICKETS_EIGENE`), Buchhaltung ohne Ticketrechte, nur Admin verwaltet Benutzer/API |
| `security/RechteMatrixIntegrationTest` | Matrix oben (26 Adressen × 4 Rollen), Audit je Ablehnung, Buchhaltung kann auch mit gebauten POST-Anfragen nichts ändern (inkl. aller 9 Ticket-POST-Endpunkte), keine Knöpfe zum Ändern, Sachbearbeitung bucht für andere, keine Rechteausweitung |
| `security/TicketIntegrationTest` | Anliegen anlegen und Sichtbarkeit je Kunde, 403 + Audit bei fremden Tickets/Reservierungen/Kunden-IDs und internen Vorgangsarten, Pflichtbezüge (`RUECKGABE`, `WERKSTATT`), Priorität und Kanal serverseitig, Trennung interner Notizen und Mitarbeiter-Benutzernamen, alle Statusübergänge (inkl. 409 bei `GESCHLOSSEN` und Doppelübernahme), Zuweisungsregeln, Audit-Log ohne Freitexte, Löschsperre an Maschinen, Stundendrossel |
| `security/FreigabeIntegrationTest` | Kunde fragt an (Maschine vorgemerkt, Doppelanfrage abgelehnt), Sachbearbeitung/Admin bestätigt, Ablehnen nur mit Begründung (Maschine wieder frei, Kunde sieht den Grund), nur offene Anfragen entscheidbar, Buchhaltung/Kunde → 403 auch mit gebauten Anfragen und direkt am Service, Kunde zieht zurück, Mitarbeiter darf nicht kommentarlos stornieren, Mail-Events, Startseiten-Hinweis, Statusfilter |
| `service/AbrechnungIntegrationTest` | Tage über Monatsgrenzen, Preis-Snapshot nach Preiserhöhung, MwSt., Stornos, ungültige Zeiträume, `@PreAuthorize`, Excel-Inhalt (Blätter, Formeln, Formel-Injektion), Audit-Eintrag |
| `security/SicherheitRollenIntegrationTest`, `BenutzerVerwaltungIntegrationTest`, `LetzterAdminSperreIntegrationTest` | bestehende Tests, an die neuen Rollen angepasst |
