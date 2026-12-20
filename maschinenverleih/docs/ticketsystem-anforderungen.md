# Anforderungen: Ticketsystem (Stufe 1 / MVP, User Story 17)

Diese Datei ist die verbindliche fachliche und technische Spezifikation für die erste Ausbaustufe des
Ticketsystems im Maschinenverleih. Die Projektgrundlagen (Rollen, Muster, Konventionen, Bauen und Testen) stehen in
[ticketsystem-gemini-prompt.md](ticketsystem-gemini-prompt.md), Abschnitt 3. Hintergrund und Quellen stehen in
[ticketsystem-recherche.md](ticketsystem-recherche.md).

**Verbindlichkeit:** **Muss** = Pflicht für die Abnahme. **Soll** = umsetzen, wenn alle Muss-Punkte fertig und
grün sind. **Nicht im Umfang** = ausdrücklich nicht bauen (Abschnitt 20).

**Reihenfolge der Umsetzung:**

| Teil | Inhalt | Verbindlichkeit |
|---|---|---|
| A | Datenmodell: Migration 007, Enums, Entities, Repositories | Muss |
| B | Rechte, Zugriffsprüfung, URL-Regeln, `TicketService` mit Audit | Muss |
| C | Weboberfläche: Typauswahl, Formular, Listen, Detailseite | Muss |
| D | E-Mails an Kunden | Muss |
| E | Startseite, Navigation, Einstiege aus Reservierung und Maschine, Löschsperre | Muss (einzelne Punkte Soll) |
| F | Anbindung des Hilfe-Assistenten | Soll |
| G | Datenschutzerklärung und Dokumentation | Muss |

---

## 1. Ziel und Umfang

Kunden melden Anliegen zu ihren Reservierungen online: eine Störung während der Miete, einen Schaden, eine
Reklamation, eine Rechnungsfrage oder eine allgemeine Frage. Sie verfolgen den Bearbeitungsstand und antworten auf
Rückfragen. Sachbearbeitung und Administrator bearbeiten alle Anliegen an einer Stelle: übernehmen oder zuweisen,
Priorität setzen, Kunden antworten, interne Notizen schreiben, lösen und schließen. Zusätzlich erfassen Mitarbeiter
zwei rein interne Vorgangsarten: die **Rückgabe-Abweichung** (Schaden, fehlendes Zubehör oder Reinigung bei der
Rücknahme) und den **Werkstattauftrag** (Reparatur, Wartung oder Prüfung einer Maschine).

Warum Kunden selbst melden dürfen: Nach § 536c BGB muss der Mieter einen Mangel unverzüglich anzeigen. Ein Ticket
mit Zeitstempel dient beiden Seiten als Nachweis. Deshalb sind Zeitstempel und Verlauf unveränderlich.

Das Ticketsystem ist ein **eigenes Modul in der bestehenden Anwendung**, kein externes Tool. Es ist nur nach der
Anmeldung erreichbar.

---

## 2. Festgelegte Entscheidungen

Diese Punkte sind entschieden. Weiche nicht davon ab, ohne zu fragen.

| # | Thema | Entscheidung |
|---|---|---|
| 1 | Zielgruppe | Hybrid **mit Login**: Kunden melden eigene Anliegen, Mitarbeiter bearbeiten alles und legen interne Vorgänge an. **Kein öffentliches Formular** ohne Anmeldung. |
| 2 | Begriffe | Code und Datenbank: `ticket`. Kundenoberfläche: „**Anliegen**“ („Anliegen melden“, „Meine Anliegen“, „Anliegen Nr. 12“). Mitarbeiteroberfläche: „**Ticket**“ („Tickets“, „Ticket Nr. 12“). |
| 3 | Nummer | Die Datenbank-ID ohne Präfix, angezeigt als „Anliegen Nr. 12“ bzw. „Ticket Nr. 12“. **Nicht** „#12“ (das ist die Reservierungsnummer) und **kein** Buchstabenpräfix wie „T-12“ (Kollision mit dem Inventarnummernmuster im Chat). |
| 4 | Vorgangsarten | 5 Kundentypen und 2 interne Typen (Abschnitt 5). Verlängerung, Abholung und Lieferung sind **keine** Tickettypen. |
| 5 | Buchhaltung | Im MVP **kein Zugriff** auf Tickets. |
| 6 | Status | 5 Status (Abschnitt 6). Schließen von Hand, kein automatisches Schließen. |
| 7 | Scheduler | Keiner. Kein `@Scheduled`/`@EnableScheduling`. Wartezeiten werden bei der Anzeige berechnet. |
| 8 | Benachrichtigung der Mitarbeiter | Nur in der Anwendung (Startseite, Liste), **keine Mitarbeiter-Mails**. |
| 9 | Anhänge und Fotos | **Nicht im MVP.** |
| 10 | Navigation | Kunde: neuer Menüpunkt „Meine Anliegen“. Mitarbeiter: **kein** neuer Menüpunkt. Einstieg über die Startseite und Kontextlinks. |
| 11 | Maschinenstatus | Das Ticket ändert den Maschinenstatus **nicht automatisch**. Es zeigt den aktuellen Status und verlinkt auf das vorhandene Maschinenformular. Kein neuer Status „Defekt“. |
| 12 | Löschfrist | Dokumentieren: 6 Monate nach dem Schließen. Rechnungsfragen und Reklamationen 6 Jahre (Handelsbrief, § 257 HGB, § 147 AO). Im Projekt spätestens zum Projektende. **Keine automatische Löschung** im MVP. |
| 13 | Fremde Tickets | **403 mit Audit-Eintrag** (wie bei Reservierungen), nicht vorhandene **404**. |
| 14 | Fristen/SLA | Nicht im MVP. Angezeigt wird nur die Wartezeit („seit 3 Tagen“). Die Sortierung erfolgt nach Priorität und Alter. |
| 15 | Problem- und Change-Management | Nicht im MVP (Stufe 4). |
| 16 | Story | Eine Story, **US 17**, für das MVP (Text in Abschnitt 18). |
| 17 | Notfallhinweis | Im Formular bei Störung und Schaden: Notruf 112 und ein Verweis auf die Telefonnummer im Impressum (Details in 11.2). |

---

## 3. Begriffe und Anzeigetexte

| Konstante | Mitarbeitersicht | Kundensicht |
|---|---|---|
| Ticket | „Ticket Nr. 12“ | „Anliegen Nr. 12“ |
| Liste | „Tickets“ | „Meine Anliegen“ |
| Anlegen | „Ticket anlegen“ | „Anliegen melden“ |
| Antwort eines Mitarbeiters | Benutzername des Verfassers | „Antwort der Sachbearbeitung“ (**nie** Benutzernamen von Mitarbeitern zeigen) |
| Nachricht des Kunden | „Kunde: <Anzeigename>“ | „Ihre Nachricht“ |
| Interne Notiz | „Interne Notiz – für Kunden nicht sichtbar“ | – (wird nie geladen) |

---

## 4. Rollen und Rechte (Teil B)

### 4.1 Neue Berechtigungen (in `model/Berechtigung.java`, mit Javadoc wie die vorhandenen)

| Berechtigung | Bedeutung |
|---|---|
| `TICKETS_EIGENE` | Kunde: eigene Anliegen melden, ansehen, beantworten, wieder öffnen |
| `TICKETS_ALLE_LESEN` | alle Tickets ansehen |
| `TICKETS_ALLE_BEARBEITEN` | Tickets anlegen (auch für Kunden und interne), übernehmen, zuweisen, Priorität ändern, antworten, interne Notizen, lösen, schließen, wieder öffnen |

### 4.2 Zuordnung in `model/Rolle.java`

| Rolle | neu |
|---|---|
| `ADMINISTRATOR` | `TICKETS_ALLE_LESEN`, `TICKETS_ALLE_BEARBEITEN` – **Ausschlussmenge erweitern:** `EnumSet.complementOf(EnumSet.of(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN, TICKETS_EIGENE))` |
| `SACHBEARBEITUNG` | `TICKETS_ALLE_LESEN`, `TICKETS_ALLE_BEARBEITEN`. Beschreibungstext ergänzen („… Anliegen von Kunden bearbeiten …“) |
| `BUCHHALTUNG` | keine |
| `KUNDE` | `TICKETS_EIGENE`. Beschreibungstext ergänzen („… meldet Anliegen zu eigenen Reservierungen …“) |

`RolleTest` anpassen: Die Prüfung „Mitarbeiter- und Kundenrechte schließen sich aus“ zählt `TICKETS_EIGENE` als
Kundenrecht, die Sachbearbeitung erwartet die neuen Rechte, die Buchhaltung hat keine Ticketrechte, und der
Administrator hat `TICKETS_EIGENE` **nicht**.

### 4.3 Prüfung je Datensatz (`security/ZugriffsPruefung.java`)

Neue Methoden nach dem Muster der Reservierungsmethoden (eigene Methoden, die vorhandenen nicht umbauen):

- `siehtAlleTickets()` = hat `TICKETS_ALLE_LESEN`, `bearbeitetAlleTickets()` = hat `TICKETS_ALLE_BEARBEITEN`.
- `pruefeTicketLesezugriff(Long ticketKundeId, Long ticketId)`: erlaubt mit `TICKETS_ALLE_LESEN` oder für einen Kunden
  mit `TICKETS_EIGENE`, wenn `ticketKundeId` seine eigene Kunden-ID ist. Sonst
  `FremderDatensatzException("ticket", ticketId)`. Ein Ticket ohne Kunde (Werkstattauftrag) sehen nur Mitarbeiter.
- `pruefeTicketSchreibzugriff(Long ticketKundeId, Long ticketId)`: dasselbe mit `TICKETS_ALLE_BEARBEITEN`.
- Kunde beim Anlegen: Mitarbeiter mit `TICKETS_ALLE_BEARBEITEN` wählen den Kunden. Ein Kunde ist immer er selbst.
  Eine mitgeschickte fremde Kunden-ID ergibt 403 mit Audit (wie `kundeFuerBuchung`).
- Eine vorausgefüllte oder abgeschickte **Reservierung eines fremden Kunden** ergibt bei Kunden 403 mit Audit
  (`FremderDatensatzException("reservierung", id)`).
- Ein Kunde, der einen **internen Typ** (`RUECKGABE`, `WERKSTATT`) anfordert oder abschickt, erhält 403 mit Audit
  (eine `AccessDeniedException`, damit der zentrale Handler protokolliert).

### 4.4 Adressen und URL-Regeln (`config/SecurityConfig.java`, **vor** `anyRequest()`)

| Methode | Adresse | Zweck | URL-Regel | zusätzlich |
|---|---|---|---|---|
| GET | `/tickets` | Liste | `TICKETS_ALLE_LESEN` oder `TICKETS_EIGENE` | Kunde: nur eigene |
| GET | `/tickets/neu` | Typauswahl (ohne `typ`) bzw. Formular (mit `typ`) | `TICKETS_ALLE_BEARBEITEN` oder `TICKETS_EIGENE` | 4.3 |
| POST | `/tickets` | anlegen | `TICKETS_ALLE_BEARBEITEN` oder `TICKETS_EIGENE` | 4.3 |
| GET | `/tickets/{id}` | Detail | `TICKETS_ALLE_LESEN` oder `TICKETS_EIGENE` | `pruefeTicketLesezugriff` |
| POST | `/tickets/{id}/antwort` | öffentliche Nachricht (Kunde oder Mitarbeiter) | `TICKETS_ALLE_BEARBEITEN` oder `TICKETS_EIGENE` | `pruefeTicketSchreibzugriff` |
| POST | `/tickets/{id}/wiedereroeffnen` | Gelöst → In Bearbeitung | `TICKETS_ALLE_BEARBEITEN` oder `TICKETS_EIGENE` | `pruefeTicketSchreibzugriff` |
| POST | `/tickets/{id}/notiz` | interne Notiz | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |
| POST | `/tickets/{id}/uebernehmen` | sich selbst zuweisen | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |
| POST | `/tickets/{id}/zuweisen` | einem Bearbeiter zuweisen | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |
| POST | `/tickets/{id}/prioritaet` | Priorität ändern | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |
| POST | `/tickets/{id}/loesen` | als gelöst markieren | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |
| POST | `/tickets/{id}/schliessen` | schließen | `TICKETS_ALLE_BEARBEITEN` | `@PreAuthorize` |

Reihenfolge der Regeln (die erste passende gewinnt):

```java
.requestMatchers(HttpMethod.POST, "/tickets/*/notiz", "/tickets/*/uebernehmen", "/tickets/*/zuweisen",
        "/tickets/*/prioritaet", "/tickets/*/loesen", "/tickets/*/schliessen")
.hasAuthority(TICKETS_ALLE_BEARBEITEN.name())
.requestMatchers("/tickets/neu").hasAnyAuthority(TICKETS_ALLE_BEARBEITEN.name(), TICKETS_EIGENE.name())
.requestMatchers(HttpMethod.POST, "/tickets", "/tickets/*/antwort", "/tickets/*/wiedereroeffnen")
.hasAnyAuthority(TICKETS_ALLE_BEARBEITEN.name(), TICKETS_EIGENE.name())
.requestMatchers("/tickets/**").hasAnyAuthority(TICKETS_ALLE_LESEN.name(), TICKETS_EIGENE.name())
```

Die Service-Methoden für Mitarbeiter tragen zusätzlich `@PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")`,
die Lesemethode für alle Tickets `@PreAuthorize("hasAuthority('TICKETS_ALLE_LESEN')")`. Eine REST-API für Tickets
gibt es im MVP nicht.

---

## 5. Vorgangsarten (Enum `TicketTyp`)

| Konstante | Anzeigename | Kurzbeschreibung (für die Typauswahl) | Wer legt an | Bezug | Prioritätsfragen |
|---|---|---|---|---|---|
| `STOERUNG` | Störung / Ausfall | Eine gemietete Maschine funktioniert nicht oder ist ausgefallen. | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `SCHADEN` | Schaden | Es ist ein Schaden entstanden, z. B. durch einen Unfall. | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `REKLAMATION` | Reklamation | Die Maschine war bei der Übergabe mangelhaft oder entsprach nicht der Bestellung. | Kunde, Mitarbeiter | Reservierung empfohlen | ja |
| `RECHNUNG` | Rechnungsfrage | Frage oder Einspruch zu einer Rechnung oder einem Preis. | Kunde, Mitarbeiter | optional | nein |
| `FRAGE` | Allgemeine Frage | Fragen zu Bedienung, Sicherheit oder zum Ablauf. | Kunde, Mitarbeiter | optional | nein |
| `RUECKGABE` | Rückgabe-Abweichung | Bei der Rücknahme festgestellt: Schaden, fehlendes Zubehör, Reinigung, Tank. | **nur Mitarbeiter** | **Reservierung Pflicht** (Status `BESTAETIGT`); Kunde und Maschine kommen aus der Reservierung | nein |
| `WERKSTATT` | Werkstattauftrag | Reparatur, Wartung oder Prüfung einer Maschine. | **nur Mitarbeiter** | **Maschine Pflicht**, kein Kunde, keine Reservierung | nein |

Regeln:
- Die Methode `nurIntern()` gilt für `RUECKGABE` und `WERKSTATT`.
- Bei den Kundentypen gehört das Ticket immer genau einem Kunden. Eine angegebene Reservierung muss diesem Kunden
  gehören, sonst 400 bzw. bei Kunden 403 (4.3). Die Maschine ergibt sich aus der Reservierung. Eine eigene
  Maschinenauswahl gibt es nur beim Werkstattauftrag.
- **Kanal** (Enum `TicketKanal`, nur für die Statistik, nicht sicherheitsrelevant), bestimmt der Server:
  - Kunde: `PORTAL`, bzw. `ASSISTENT`, wenn der Link aus dem Hilfe-Assistenten `kanal=ASSISTENT` mitgibt.
  - Mitarbeiter mit Kundentyp: `TELEFON`.
  - Mitarbeiter mit internem Typ: `INTERN`.
  - Andere mitgeschickte Werte ignoriert der Server.
- Ein `RUECKGABE`-Ticket gehört zum Kunden der Reservierung und ist für ihn unter „Meine Anliegen“ **sichtbar**,
  allerdings ohne interne Notizen (Transparenz, Art. 15 DSGVO). Ein `WERKSTATT`-Ticket sieht kein Kunde.

---

## 6. Status und Übergänge (Enum `TicketStatus`)

| Konstante | Mitarbeitersicht | Kundensicht | offen? |
|---|---|---|---|
| `NEU` | Neu | Eingegangen | ja |
| `IN_BEARBEITUNG` | In Bearbeitung | In Bearbeitung | ja |
| `WARTET_AUF_KUNDE` | Wartet auf Kunde | Wartet auf Ihre Antwort | ja |
| `GELOEST` | Gelöst | Gelöst – bitte prüfen | nein (aber wieder zu öffnen) |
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

| Aktion | Wer | erlaubt in | Ergebnis | Nebenwirkungen |
|---|---|---|---|---|
| Anlegen | Kunde (Kundentypen), Mitarbeiter (alle Typen) | – | `NEU` | Priorität (Abschnitt 7), Mail „Eingang“ bei Kundentypen |
| Übernehmen | Mitarbeiter | offen, **nur wenn niemand zuständig ist** | `NEU` → `IN_BEARBEITUNG`, sonst unverändert | `zustaendig` = ich. Ist schon jemand zuständig: 409 „Das Ticket wurde inzwischen von <name> übernommen.“ |
| Zuweisen | Mitarbeiter | `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE` | `NEU` → `IN_BEARBEITUNG`, sonst unverändert | Ziel muss ein **aktives** Konto sein, dessen Rolle `TICKETS_ALLE_BEARBEITEN` hat, sonst 400 |
| Antwort an den Kunden | Mitarbeiter | `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE` (nicht beim Werkstattauftrag) | `IN_BEARBEITUNG`, mit Haken „Auf Antwort des Kunden warten“ `WARTET_AUF_KUNDE` | Bei `NEU` ohne Zuständigen wird der Antwortende zuständig. Mail „Antwort“ |
| Nachricht des Kunden | Kunde (eigenes Ticket) | `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE` | `WARTET_AUF_KUNDE` → `IN_BEARBEITUNG`, sonst unverändert | keine Mail |
| Interne Notiz | Mitarbeiter | alles außer `GESCHLOSSEN` | unverändert | keine Mail |
| Priorität ändern | Mitarbeiter | offen | unverändert | – |
| Als gelöst markieren | Mitarbeiter | `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE` | `GELOEST` | `loesung` Pflicht (für den Kunden sichtbar), `geloest_am` = jetzt, ohne Zuständigen wird der Lösende zuständig. Mail „Gelöst“ |
| Wieder öffnen | Kunde (eigenes Ticket) oder Mitarbeiter | `GELOEST` | `IN_BEARBEITUNG` | Pflichttext: beim Kunden als öffentliche Nachricht („Problem besteht weiter“), beim Mitarbeiter als interne Notiz. `geloest_am` = `NULL` |
| Schließen | Mitarbeiter | `GELOEST` | `GESCHLOSSEN` | `geschlossen_am` = jetzt, keine Mail |
| Direkt schließen | Mitarbeiter | `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE` | `GESCHLOSSEN` | Abschlussgrund Pflicht, wird als `loesung` gespeichert. `geschlossen_am` = jetzt. Mail „Abgeschlossen“ |

Allgemein:
- Jede Änderung lädt das Ticket mit Zeilensperre (`findeUndSperre`) und prüft danach den Status. Eine unzulässige
  Aktion ergibt **409** mit deutscher Meldung, z. B. „Das Ticket ist geschlossen – bitte melden Sie ein neues
  Anliegen.“ oder „Nur offene Tickets können als gelöst markiert werden – das Ticket ist gelöst.“
- Jede Änderung und jede Nachricht setzt `geaendert_am` = jetzt (= „letzte Aktivität“).
- Nachrichten sind **unveränderlich**: kein Bearbeiten, kein Löschen. Eine Korrektur ist eine neue Nachricht.
- Die Übergänge stehen an **einer** Stelle (z. B. Methoden am Enum oder im Service) und werden tabellarisch getestet
  (Abschnitt 17).

---

## 7. Priorität (Enum `TicketPrioritaet`)

| Konstante | Anzeigename | Bedeutung |
|---|---|---|
| `KRITISCH` | Kritisch (P1) | Gefahr für Personen oder Sachen |
| `HOCH` | Hoch (P2) | Maschine im Einsatz und funktioniert nicht |
| `NORMAL` | Normal (P3) | übliche Meldung zu einer Maschine |
| `NIEDRIG` | Niedrig (P4) | Frage, Rechnung, Wunsch |

**Kunde:** Er wählt die Priorität nie selbst. Bei `STOERUNG`, `SCHADEN` und `REKLAMATION` beantwortet er zwei
Ja/Nein-Fragen (Radio-Buttons, Vorauswahl „Nein“):
1. „Ist die Maschine gerade im Einsatz und funktioniert nicht (mehr)?“ (`maschineSteht`)
2. „Besteht eine Gefahr für Personen oder Sachen?“ (`gefahr`)

Der Server berechnet daraus die Priorität (eine statische, getestete Methode):

```
gefahr == ja                                        -> KRITISCH
maschineSteht == ja                                 -> HOCH
typ in (STOERUNG, SCHADEN, REKLAMATION,
        RUECKGABE, WERKSTATT)                       -> NORMAL
sonst (RECHNUNG, FRAGE)                             -> NIEDRIG
```

**Mitarbeiter:** Beim Anlegen gibt es eine Auswahlliste „Priorität“ mit dem berechneten Wert als Vorauswahl, später
kann er sie jederzeit ändern. **Der Kunde sieht die Priorität nicht.**

---

## 8. Datenmodell (Teil A)

### 8.1 Migration `db/migrationen/007_ticketsystem.sql`

Übernimm diesen Entwurf und ergänze den Kopfkommentar im Stil von `006_hilfe_assistent.sql`: Zweck je Tabelle,
„Ausführen: einmalig NACH 006_hilfe_assistent.sql, als Schema-Besitzer (fynn) – BEVOR die neue Version auf den
Server kommt“, Server/CI-Hinweis, „darf gefahrlos mehrfach laufen und läuft in EINER Transaktion“. Kommentare in
ASCII-Umschrift.

```sql
SET client_encoding TO 'UTF8';
SET search_path TO maschinenverleih;

BEGIN;

-- 1. Tickets ----------------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ticket (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    typ              VARCHAR(20)   NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'NEU',
    prioritaet       VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    kanal            VARCHAR(20)   NOT NULL DEFAULT 'PORTAL',
    betreff          VARCHAR(150)  NOT NULL,
    beschreibung     VARCHAR(2000) NOT NULL,
    kunde_id         BIGINT,                       -- NULL nur beim Werkstattauftrag
    reservierung_id  BIGINT,
    maschine_id      BIGINT,
    erstellt_von_id  BIGINT        NOT NULL,       -- benutzer (Konten werden nie geloescht, nur deaktiviert)
    zustaendig_id    BIGINT,                       -- bearbeitender Mitarbeiter, NULL = nicht zugewiesen
    loesung          VARCHAR(2000),                -- Loesung bzw. Abschlussgrund, fuer den Kunden sichtbar
    erstellt_am      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    geaendert_am     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- letzte Aktivitaet
    geloest_am       TIMESTAMP,
    geschlossen_am   TIMESTAMP,
    CONSTRAINT fk_ticket_kunde        FOREIGN KEY (kunde_id)        REFERENCES kunde (id),
    CONSTRAINT fk_ticket_reservierung FOREIGN KEY (reservierung_id) REFERENCES reservierung (id),
    CONSTRAINT fk_ticket_maschine     FOREIGN KEY (maschine_id)     REFERENCES maschine (id),
    CONSTRAINT fk_ticket_erstellt_von FOREIGN KEY (erstellt_von_id) REFERENCES benutzer (id),
    CONSTRAINT fk_ticket_zustaendig   FOREIGN KEY (zustaendig_id)   REFERENCES benutzer (id),
    CONSTRAINT ck_ticket_typ CHECK (typ IN ('STOERUNG','SCHADEN','REKLAMATION','RECHNUNG','FRAGE','RUECKGABE','WERKSTATT')),
    CONSTRAINT ck_ticket_status CHECK (status IN ('NEU','IN_BEARBEITUNG','WARTET_AUF_KUNDE','GELOEST','GESCHLOSSEN')),
    CONSTRAINT ck_ticket_prioritaet CHECK (prioritaet IN ('NIEDRIG','NORMAL','HOCH','KRITISCH')),
    CONSTRAINT ck_ticket_kanal CHECK (kanal IN ('PORTAL','ASSISTENT','TELEFON','INTERN')),
    CONSTRAINT ck_ticket_betreff CHECK (btrim(betreff) <> ''),
    CONSTRAINT ck_ticket_beschreibung CHECK (btrim(beschreibung) <> ''),
    -- Werkstattauftrag: nie ein Kunde, immer eine Maschine, keine Reservierung. Alle anderen: genau ein Kunde.
    CONSTRAINT ck_ticket_kundenbezug CHECK ((typ = 'WERKSTATT') = (kunde_id IS NULL)),
    CONSTRAINT ck_ticket_werkstatt CHECK (typ <> 'WERKSTATT' OR (maschine_id IS NOT NULL AND reservierung_id IS NULL)),
    -- Rueckgabe-Abweichung: immer zu einer Reservierung
    CONSTRAINT ck_ticket_rueckgabe CHECK (typ <> 'RUECKGABE' OR reservierung_id IS NOT NULL),
    -- Geloest und geschlossen nur mit Text fuer den Kunden
    CONSTRAINT ck_ticket_loesung CHECK (status NOT IN ('GELOEST','GESCHLOSSEN')
                                        OR (loesung IS NOT NULL AND btrim(loesung) <> '')),
    CONSTRAINT ck_ticket_geloest_am CHECK (status <> 'GELOEST' OR geloest_am IS NOT NULL),
    CONSTRAINT ck_ticket_geschlossen_am CHECK ((status = 'GESCHLOSSEN') = (geschlossen_am IS NOT NULL))
);

-- Arbeitsliste der Sachbearbeitung (wie ix_reservierung_angefragt)
CREATE INDEX IF NOT EXISTS ix_ticket_offen        ON ticket (erstellt_am)
    WHERE status IN ('NEU','IN_BEARBEITUNG','WARTET_AUF_KUNDE');
CREATE INDEX IF NOT EXISTS ix_ticket_kunde        ON ticket (kunde_id);
CREATE INDEX IF NOT EXISTS ix_ticket_reservierung ON ticket (reservierung_id);
CREATE INDEX IF NOT EXISTS ix_ticket_maschine     ON ticket (maschine_id);
CREATE INDEX IF NOT EXISTS ix_ticket_zustaendig   ON ticket (zustaendig_id);

-- 2. Verlauf: oeffentliche Nachrichten und interne Notizen ---------------------------------------------
CREATE TABLE IF NOT EXISTS ticket_nachricht (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ticket_id     BIGINT        NOT NULL,
    verfasser_id  BIGINT        NOT NULL,                -- benutzer
    text          VARCHAR(2000) NOT NULL,
    intern        BOOLEAN       NOT NULL DEFAULT FALSE,  -- wie kunde.bemerkung: nie in Kundenansicht oder Mail
    erstellt_am   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ticket_nachricht_ticket    FOREIGN KEY (ticket_id)    REFERENCES ticket (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_nachricht_verfasser FOREIGN KEY (verfasser_id) REFERENCES benutzer (id),
    CONSTRAINT ck_ticket_nachricht_text CHECK (btrim(text) <> '')
);
CREATE INDEX IF NOT EXISTS ix_ticket_nachricht_ticket ON ticket_nachricht (ticket_id, erstellt_am);

-- 3. Rechte fuer den Datenbank-Benutzer der Anwendung (nur auf dem Server, in der CI gibt es ihn nicht) -----
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'maschinenverleih_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON ticket, ticket_nachricht TO maschinenverleih_app;
    END IF;
END
$$;

COMMIT;
```

`audit_log` bleibt unverändert, es gibt keine neue `AuditAktion`.

### 8.2 Java-Seite

- `model/TicketTyp`, `model/TicketStatus`, `model/TicketPrioritaet` und `model/TicketKanal` mit Anzeigenamen
  (Abschnitte 3, 5, 6, 7). Bei `TicketStatus` gibt es Mitarbeiter- und Kundenbezeichnung sowie `istOffen()`, bei
  `TicketTyp` `nurIntern()` und die Kurzbeschreibung.
- `model/Ticket` und `model/TicketNachricht`: `@Entity`, `@ManyToOne(fetch = LAZY)` auf Kunde, Reservierung,
  Maschine und Benutzer, Enums `@Enumerated(STRING)`, Zeitstempel `LocalDateTime`, `erstelltAm`/`geaendertAm` per
  `@PrePersist`. Zustandsänderungen über sprechende Methoden (`loesen(text)`, `schliessen(text)`, …) statt nackter
  Setter, wo es sich anbietet (Vorbild: `Reservierung.ablehnen`).
- `repository/TicketRepository`:
  - `findeUndSperre(id)` (`@Lock(PESSIMISTIC_WRITE)`).
  - Listenabfragen mit `JOIN FETCH` (kein N+1, Vorbild `ReservierungRepository.suche`): alle mit Filter für
    Mitarbeiter, eigene für einen Kunden, je Reservierung.
  - Zähler für die Startseite und `existsByMaschineId`.
- `repository/TicketNachrichtRepository`:
  - eine Methode **nur für öffentliche Nachrichten** (`intern = false`) für Kundenansichten,
  - eine Methode für alle Nachrichten (Mitarbeiter),
  - jeweils chronologisch sortiert.
- `dto/`:
  - `TicketRequest` (Record mit Bean Validation und deutschen Meldungen):
    - `@NotNull` Typ
    - `@NotBlank @Size(max = 150)` Betreff
    - `@NotBlank @Size(max = 2000)` Beschreibung
    - optional `kundeId`, `reservierungId`, `maschineId`, `maschineSteht`, `gefahr`, Priorität.
    - Die bedingten Pflichtfelder (Abschnitt 5) prüft der Service und meldet sie feldgenau
      (`pruefung.uebernehme`).
  - `TicketResponse` für die Ansichten.
  - `TicketNachrichtResponse`.
  - Für das Audit **eigene Records ohne Freitexte**:
    - `TicketProtokoll` (id, typ, status, prioritaet, kanal, kundeId, reservierungId, maschineId, zuständiger
      Benutzername, geloestAm, geschlossenAm),
    - `TicketNachrichtProtokoll` (id, ticketId, intern, Benutzername des Verfassers).
    - **Betreff, Beschreibung, Lösung und Nachrichtentexte kommen nie ins Audit-Log** (Datenminimierung).

---

## 9. Service-Logik (Teil B)

`service/TicketService`, `@Transactional` an jeder Methode (lesend `readOnly = true`). Grob:

| Methode | Absicherung | Aufgabe |
|---|---|---|
| `alle(filter)` | `@PreAuthorize TICKETS_ALLE_LESEN` | Mitarbeiterliste (Abschnitt 11.3) |
| `eigene(kundeId)` | Controller übergibt `eigeneKundeId()` | Kundenliste |
| `finde(id)` | Controller prüft danach `pruefeTicketLesezugriff` | Detail |
| `nachrichten(id, mitIntern)` | Kunden immer `mitIntern = false` | Verlauf |
| `anlegen(request, kanal)` | Controller erzwingt Kunde und Typ (4.3) | Abschnitte 5–7, Audit `ANGELEGT`, Mail-Event |
| `antwortVonKunde(id, text)` | Controller: `pruefeTicketSchreibzugriff` | Abschnitt 6 |
| `antwortVonMitarbeiter(id, text, warten)` | `@PreAuthorize TICKETS_ALLE_BEARBEITEN` | Abschnitt 6, Mail-Event |
| `notiz(id, text)` | `@PreAuthorize TICKETS_ALLE_BEARBEITEN` | interne Notiz |
| `uebernehmen(id)`, `zuweisen(id, benutzerId)`, `prioritaetAendern(id, p)` | `@PreAuthorize TICKETS_ALLE_BEARBEITEN` | Abschnitt 6 |
| `loesen(id, text)`, `schliessen(id, abschlussgrund)` | `@PreAuthorize TICKETS_ALLE_BEARBEITEN` | Abschnitt 6, Mail-Event |
| `wiederOeffnen(id, text)` | Controller: `pruefeTicketSchreibzugriff` | Abschnitt 6 |
| `bearbeiter()` | `@PreAuthorize TICKETS_ALLE_BEARBEITEN` | aktive Konten mit `TICKETS_ALLE_BEARBEITEN` für die Auswahl |
| Zähler | – | offen, nicht zugewiesen, kritisch offen; beim Kunden „wartet auf Sie“ (`WARTET_AUF_KUNDE` + `GELOEST`) |

- Wie in den bestehenden Controllern entscheidet der Controller, ob Kunden- oder Mitarbeitermethode aufgerufen wird
  (Vorbild: `zugriff.bearbeitetAlleReservierungen() ? reservieren(…) : anfragen(…)`).
- Der angemeldete Benutzer (für `erstellt_von` und `verfasser`) kommt aus dem `AngemeldeterBenutzer`-Principal.
  Der Service lädt das `Benutzer`-Konto, er vertraut keiner ID aus dem Formular.
- **Audit:**
  - Anlegen: `ANGELEGT`, Tabelle `ticket`, mit `TicketProtokoll`.
  - Jede Status-, Zuständigkeits- oder Prioritätsänderung: `GEAENDERT` mit altem und neuem `TicketProtokoll`.
  - Jede Nachricht und Notiz: `ANGELEGT`, Tabelle `ticket_nachricht`, mit `TicketNachrichtProtokoll`.
- **Mail-Events** werden innerhalb der Transaktion gebaut und veröffentlicht (Teil D).
- `MaschineService.loeschen`: gibt es Tickets zur Maschine, antwortet er mit 409 „Maschine hat Tickets und kann nicht
  gelöscht werden – bitte stattdessen den Status „Außer Betrieb“ setzen“. Das ist dieselbe Form wie die vorhandene
  Prüfung mit `reservierungRepository.existsByMaschineId(id)`. Ohne diese
  Sperre bricht der Fremdschlüssel das Löschen mit einem Fehler 500 ab.

---

## 10. Wartezeit statt Fristen

Kein SLA im MVP. Angezeigt wird die Wartezeit, berechnet beim Rendern: „heute“, „seit gestern“, „seit N Tagen“
(ab Eingang). In der Mitarbeiterliste wird nach Priorität (KRITISCH zuerst) und Eingang (älteste zuerst)
sortiert. Die Zeitangaben stehen zusätzlich als `<time datetime="…">` mit Datum und Uhrzeit im Format `dd.MM.yyyy,
HH:mm`.

---

## 11. Weboberfläche (Teil C)

Ein Controller `web/TicketSeitenController`, ein Formularobjekt `web/TicketFormular`, Vorlagen unter
`templates/tickets/`. Alle Seiten setzen `model.seite = "tickets"`. Alle Muster aus Prompt-Abschnitt 3.8 gelten:
Layout-Fragment, Seitentitel, Fehlerliste, Flash-Meldungen, Rückfrage-Dialog, Tabellenrahmen, Plaketten, `th:text`.

### 11.1 Typauswahl `GET /tickets/neu` (ohne `typ`)

- Kopf: Überzeile, `<h1>` „Anliegen melden“ bzw. „Ticket anlegen“, kurzer Einleitungstext.
- Liste der Typen als Links (`<ul>` mit `<li><a>`). Je Typ eine Zeile mit Anzeigename (fett) und Kurzbeschreibung,
  Ziel: `/tickets/neu?typ=X`. Mitgegebene Parameter `reservierung` und `kanal` reicht der Link weiter.
- Mitarbeiter sehen zusätzlich eine zweite Gruppe „Interne Vorgänge“ mit `RUECKGABE` und `WERKSTATT`, jeweils mit
  eigener Überschrift `<h2>`.
- Notfallhinweis (11.2) auch hier.

### 11.2 Formular `GET /tickets/neu?typ=X`, `POST /tickets`

- Brotkrumen „Meine Anliegen › Anliegen melden“ bzw. „Tickets › Ticket anlegen“, `<h1>` z. B. „Störung melden“.
- Fieldset „Worum geht es?“:
  - Art als Text mit Link „Andere Art wählen“ (zur Typauswahl), der Typ selbst als verstecktes Feld.
  - **Kunde** (nur Mitarbeiter, bei Kundentypen, Pflicht): Auswahlliste der Kunden „Anzeigename (Kundennummer)“ wie
    in der Reservierungsliste.
  - **Reservierung**:
    - Kunde: optional, nur eigene Reservierungen, neueste zuerst, Text „#12 · Minibagger · 01.12.–05.12.2026
      (Bestätigt)“, erster Eintrag „Keine bestimmte Reservierung“.
    - Bei `RUECKGABE` Pflicht.
    - Vorbelegung aus `?reservierung=`.
  - **Maschine** (nur `WERKSTATT`, Pflicht): Auswahlliste „Bezeichnung (Inventarnummer)“, Vorbelegung aus
    `?maschine=`.
- Fieldset „Ihre Meldung“ (Mitarbeiter: „Meldung“):
  - **Betreff** (Pflicht, `maxlength=150`).
  - **Beschreibung** (Pflicht, `maxlength=2000`) mit Hinweis je Typ, z. B. bei der Störung: „Seit wann? Was genau
    passiert? Was haben Sie schon versucht? Wo steht die Maschine?“
- Fieldset „Dringlichkeit“:
  - Kunde, nur `STOERUNG`, `SCHADEN`, `REKLAMATION`: die zwei Ja/Nein-Fragen aus Abschnitt 7, je als eigene
    `fieldset`/`legend`-Gruppe mit Radio-Buttons.
  - Mitarbeiter: Auswahlliste „Priorität“.
- **Notfallhinweis** (`meldung meldung--info`) bei `STOERUNG` und `SCHADEN`: „Bei Gefahr für Personen wählen Sie
  sofort den Notruf 112. Ist eine Maschine ausgefallen und es eilt, rufen Sie uns zusätzlich an – die Telefonnummer
  finden Sie im Impressum.“
  - **Muss:** „Impressum“ ist ein Link auf `/impressum`. Keine Telefonnummer abtippen oder erfinden.
  - **Soll:** Die Nummer steht direkt im Hinweis als `tel:`-Link. Dafür lagerst du den vorhandenen `tel:`-Link aus
    `templates/impressum.html` in ein gemeinsames Fragment aus, das beide Seiten nutzen. Das Impressum muss danach
    genauso aussehen wie vorher, und der `ImpressumIntegrationTest` bleibt grün.
- Kunde, Hinweis über dem Absendeknopf: „Sie erhalten eine Eingangsbestätigung per E-Mail.“ Nur anzeigen, wenn der
  Mailversand bereit ist und eine E-Mail-Adresse vorliegt. Vorbild ist der Mailhinweis der Reservierung.
- Knöpfe: „Anliegen absenden“ bzw. „Ticket anlegen“ (primär), „Abbrechen“ (Link zurück).
- **Fehlerfall:** dieselbe Seite mit Fehlerliste (fokussiert), Feldfehlern, dem Präfix „Fehler: “ im Seitentitel und
  allen Eingaben erhalten.
- **Erfolg:** Redirect auf `/tickets/{id}` mit Flash-Meldung „Ihr Anliegen Nr. 12 ist eingegangen.“ (mit Mailhinweis
  wie bei der Reservierung) bzw. „Ticket Nr. 12 wurde angelegt.“.
- Soll: **Drossel** für Kunden: höchstens 10 neue Anliegen je Konto und Stunde, danach eine verständliche
  Fehlermeldung. Vorbild ist `chat/ChatDrossel`.

### 11.3 Liste `GET /tickets`

**Kunde, „Meine Anliegen“:**
- Knopf „Anliegen melden“.
- Zwei Abschnitte mit `<h2>`: „Offen“ (alle außer `GESCHLOSSEN`) und „Abgeschlossen“.
- Tabelle je Abschnitt mit `caption` („2 Anliegen“) und Spalten: Nr., Anliegen (Betreff, darunter der Typ), Bezug
  (Reservierung #12 / Maschine), Status (Plakette mit Kundenbezeichnung), letzte Aktivität, Aktion „Öffnen“
  (Icon-Knopf mit `sr-only`-Text „Anliegen Nr. 12 öffnen“).
- Leerer Zustand: „Sie haben noch keine Anliegen gemeldet“ mit Knopf.

**Mitarbeiter, „Tickets“:**
- Knopf „Ticket anlegen“ (mit `TICKETS_ALLE_BEARBEITEN`).
- Filterleiste (GET-Formular, `aria-label`):
  - **Ansicht**: „Offen“ (Standard), „Nicht zugewiesen“, „Meine Tickets“, „Alle“.
  - **Art**: alle Typen.
  - Dazu „Filter zurücksetzen“.
- Tabelle mit Spalten: Nr., Priorität (Plakette), Art, Betreff, Kunde bzw. Maschine, Zuständig (Benutzername oder
  Text „nicht zugewiesen“), Status (Plakette), Eingang (Datum und Wartezeit).
- Sortierung nach Abschnitt 10, bei „Alle“ neueste zuerst. Kein Blättern im MVP.

### 11.4 Detail `GET /tickets/{id}`

- Brotkrumen.
- Kopf: Überzeile mit der Art, `<h1>` mit dem Betreff, Zeile „Anliegen Nr. 12 · eingegangen am 18.12.2026, 10:15“,
  Status-Plakette, für Mitarbeiter zusätzlich die Priorität.
- `dl.details`:
  - Bezug: Link auf die Reservierung „#12“ mit Zeitraum, dazu die Maschine.
  - Nur für Mitarbeiter:
    - Kunde (Name, Kundennummer), Kanal, angelegt von, zuständig.
    - Bei Maschinenbezug der **aktuelle Maschinenstatus** mit Link „Maschinenstatus ändern“ auf das vorhandene
      Maschinenformular, sofern der Mitarbeiter `STAMMDATEN_BEARBEITEN` hat.
- Box „Lösung“ bzw. „Abschluss“, wenn eine `loesung` vorliegt.
- **Verlauf** (`<h2>`):
  - Geordnete Liste `<ol>`, erster Eintrag ist die ursprüngliche Beschreibung.
  - Jeder Eintrag ist ein `<article>` mit `<h3>` (Verfasser laut Abschnitt 3) und `<time datetime>`.
  - Der Text steht in einem Element mit `white-space: pre-line`.
  - Interne Notizen sind optisch abgesetzt **und** tragen den sichtbaren Text „Interne Notiz – für Kunden nicht
    sichtbar“, nicht nur eine Farbe.
- **Kunde:**
  - `NEU`, `IN_BEARBEITUNG`, `WARTET_AUF_KUNDE`: Formular „Nachricht an die Sachbearbeitung“ (Pflicht, 2000 Zeichen).
    Bei `WARTET_AUF_KUNDE` mit vorangestelltem Hinweis „Wir warten auf Ihre Antwort“.
  - `GELOEST`: Box „Ist Ihr Anliegen damit erledigt?“ mit dem Formular „Problem besteht weiter“ (Pflichttext) →
    `/wiedereroeffnen`, dazu der Hinweis, dass die Sachbearbeitung das Anliegen sonst abschließt.
  - `GESCHLOSSEN`: Hinweis „Dieses Anliegen ist abgeschlossen.“ und ein Link „Neues Anliegen melden“ mit derselben
    Reservierung.
- **Mitarbeiter** mit `TICKETS_ALLE_BEARBEITEN` und nicht `GESCHLOSSEN`, Bereich „Ticket bearbeiten“ (`<h2>`, mit
  `<h3>` je Teil):
  - **Zuständigkeit:**
    - Knopf „Übernehmen“, wenn niemand zuständig ist.
    - Formular „Zuweisen an“ (Auswahlliste der Bearbeiter) mit Knopf.
  - **Priorität:** Auswahlliste und Knopf „Priorität ändern“.
  - **Antwort an den Kunden** (nicht beim Werkstattauftrag):
    - Textfeld, Kontrollkästchen „Auf Antwort des Kunden warten“, Knopf „Antwort senden“.
    - Hinweis: „Der Kunde sieht diesen Text und erhält eine E-Mail-Benachrichtigung ohne den Text.“
  - **Interne Notiz:** Textfeld, Knopf „Notiz speichern“, Hinweis „Nur für Mitarbeiter sichtbar.“
  - **Abschließen**, wenn das Ticket offen ist:
    - Formular „Als gelöst markieren“ mit Pflichtfeld „Lösung für den Kunden“ (beim Werkstattauftrag „Ergebnis“).
    - Formular „Ohne Lösung schließen“ mit Pflichtfeld „Abschlussgrund“, mit `data-rueckfrage`.
  - Bei `GELOEST`:
    - Knopf „Ticket schließen“ (mit `data-rueckfrage`).
    - Formular „Wieder öffnen“ mit Pflichtfeld „Grund (interne Notiz)“.
- Fehler bei einem der Formulare:
  - Flash-Fehlermeldung (`role="alert"`), Redirect zurück auf die Detailseite.
  - Der eingegebene Text bleibt erhalten (Vorbild: `grund` beim Ablehnen einer Reservierung).
  - Der Fokus liegt danach auf der Meldung oder auf dem betroffenen Feld.

### 11.5 CSS

Neue Plaketten-Klassen nur mit den **vorhandenen** Farbvariablen:
- `status-neu`, `status-in_bearbeitung`, `status-wartet_auf_kunde`, `status-geloest`, `status-geschlossen`
- `prioritaet-kritisch`, `prioritaet-hoch`, `prioritaet-normal`, `prioritaet-niedrig`

Vorschlag für die Farben:
- kritisch rot, hoch gelb, normal und niedrig neutral
- wartet auf Kunde gelb, gelöst grün, geschlossen neutral

Dazu Stile für die Typauswahl, den Verlauf und die interne Notiz. Alles muss im hellen und im dunklen Modus und
bei `forced-colors` funktionieren, mit Kontrast mindestens 4,5 : 1 für Text und 3 : 1 für Rahmen und Fokus.

---

## 12. E-Mails an Kunden (Teil D)

- `service/mail/TicketMailEvent` (Record, im Service innerhalb der Transaktion gebaut):
  - Art: `EINGANG`, `ANTWORT`, `GELOEST`, `ABGESCHLOSSEN`
  - Ticket-ID, `empfaengerEmail` (darf `null` sein), Briefanrede, Kundennummer, Betreff, Typ-Anzeigename, Zeitpunkt
- `TicketMailListener` mit `@Async @TransactionalEventListener(phase = AFTER_COMMIT)`. Dazu eine neue Methode
  `sendeTicketMail(TicketMailEvent)` im `MailService` und eine HTML-Vorlage `templates/mail/ticket-benachrichtigung.html`.
  Der Textteil wird wie bei den Reservierungsmails im `MailService` selbst gebaut (Methode `textTeil`). Vorbilder sind
  `reservierung-bestaetigung.html` und `reservierung-stornierung.html`.
- Betreff der Mail z. B. „Ihr Anliegen Nr. 12 ist eingegangen“, „Neue Antwort zu Ihrem Anliegen Nr. 12“, „Ihr
  Anliegen Nr. 12 wurde gelöst“, „Ihr Anliegen Nr. 12 wurde abgeschlossen“.
- **Inhalt:**
  - Anrede, Nummer, Betreff, was passiert ist, „Den Verlauf und die Antwort sehen Sie nach der Anmeldung unter
    „Meine Anliegen“.“
  - **Kein** Nachrichtentext, **keine** internen Notizen, **keine** Mitarbeiternamen, kein Link (es gibt keine
    Basis-URL-Einstellung).
- **Wann:**
  - `EINGANG` beim Anlegen eines Kundentyps, egal über welchen Kanal.
  - `ANTWORT` bei einer öffentlichen Mitarbeiterantwort.
  - `GELOEST` beim Lösen.
  - `ABGESCHLOSSEN` nur beim direkten Schließen eines offenen Tickets.
- **Keine** Mail bei: interner Notiz, Zuweisung, Priorität, eigener Nachricht des Kunden, Schließen eines gelösten
  Tickets, Anlage von `RUECKGABE` oder `WERKSTATT`. Ohne E-Mail-Adresse wird nichts gesendet.

---

## 13. Startseite, Navigation, Einstiege (Teil E)

- **Navigation (Muss):** Für Kunden mit `TICKETS_EIGENE` kommt hinter „Meine Reservierungen“ der Eintrag „Meine
  Anliegen“ mit einem vorhandenen Symbol aus `icons.svg` und `aria-current` über `seite == 'tickets'`.
  - Für Mitarbeiter gibt es **keinen** neuen Eintrag.
  - Prüfen: Die Kopfzeile des Kunden mit 5 Einträgen bricht bei allen Breiten sauber um und scrollt nie waagrecht.
- **Startseite (Muss):**
  - Mitarbeiter mit `TICKETS_ALLE_LESEN` sehen **immer** einen Einstieg in die Ticketliste.
    - Bei offenen Tickets ist das eine Arbeitsliste wie „offene Anfragen“ (`meldung--info` als Link): „4 offene
      Tickets (davon 1 nicht zugewiesen, 1 kritisch) – jetzt ansehen“.
    - Ohne offene Tickets steht dort ein schlichter Link „Keine offenen Tickets – zur Ticketliste“.
  - Kunden mit Anliegen im Status `WARTET_AUF_KUNDE` oder `GELOEST` sehen den Hinweis „N Ihrer Anliegen warten auf
    Ihre Rückmeldung – jetzt ansehen“.
- **Reservierungsdetail (Muss):**
  - Kunde: Link „Anliegen zu dieser Reservierung melden“ → `/tickets/neu?reservierung={id}`.
  - Mitarbeiter mit `TICKETS_ALLE_BEARBEITEN`:
    - „Ticket zu dieser Reservierung anlegen“.
    - Bei `BESTAETIGT` zusätzlich „Rückgabe-Abweichung erfassen“ → `/tickets/neu?typ=RUECKGABE&reservierung={id}`.
  - Soll: eine kurze Liste der Tickets zu dieser Reservierung (Nr., Betreff, Status).
- **Maschinen (Soll):** Mitarbeiter mit `TICKETS_ALLE_BEARBEITEN` bekommen in der Maschinenliste oder auf der
  Historienseite den Link „Werkstattauftrag anlegen“ → `/tickets/neu?typ=WERKSTATT&maschine={id}`.
- **Löschsperre der Maschine (Muss):** siehe Abschnitt 9.

---

## 14. Hilfe-Assistent (Teil F, Soll – erst nach A bis E)

Grundsatz bleibt: **Der Assistent legt nichts an und speichert nichts.** Er verlinkt nur.

- Neue `ChatAktion.TICKET_MELDEN` mit `TicketMeldenHandler`:
  - Berechtigungen `TICKETS_EIGENE` oder `TICKETS_ALLE_BEARBEITEN`.
  - Text „Ich lege selbst nichts an – über diese Links melden Sie Ihr Anliegen:“, dazu `Baustein.Links` je Kundentyp
    auf `/tickets/neu?typ=X&kanal=ASSISTENT`. Mitarbeiter bekommen einen Link `/tickets/neu`.
- Neue `ChatAktion.TICKETS` mit `TicketsHandler`:
  - Kunde: Status seiner offenen Anliegen, höchstens 5 Karten, mit Link zur Detailseite. Vorbild ist
    `ReservierungenHandler`.
  - Mitarbeiter: Anzahl offener Tickets und die 5 dringendsten, Link `/tickets`, mit dem Hinweis, dass der Assistent
    nichts ändert. Vorbild ist `OffeneAnfragenHandler`.
- `AbsichtsErkennung`:
  - Stichwörter für das Melden, z. B. `schaden*`, `defekt*`, `kaputt`, `stoerung*`, `reklam*`, `beschwer*`,
    „funktioniert nicht“, `anliegen*`, `ticket*` (Gewichte passend zur vorhandenen Skala).
  - Für den Status Formulierungen wie „Stand meines Anliegens“ oder „meine Anliegen“.
  - **„Anfrage“, „#12“, „Nr. 12“ und „Anfrage 12“ bleiben Reservierungen.** Alle bisherigen Beispielsätze in
    `AbsichtsErkennungTest` müssen unverändert grün bleiben.
- `StartHandler` bei `UNKLAR`: Für Benutzer mit `TICKETS_EIGENE` kommt zusätzlich zum Impressum-Link der Link
  „Anliegen an die Sachbearbeitung senden“ → `/tickets/neu?kanal=ASSISTENT`.
- Die FAQ-Inhalte in der Datenbank (z. B. „Wie erreiche ich den Maschinenverleih?“) **nicht** per Migration ändern.
  Sie werden nach dem Livegang über `/assistent` gepflegt. Nenne Fynn im Bericht, welche FAQ man anpassen sollte.
- Tests: neue Beispielsätze in `AbsichtsErkennungTest` und Handler-Tests je Rolle (Vorbild `ChatDatenIntegrationTest`).

---

## 15. Datenschutz und Sicherheit

**Datenschutz (Teil G):**
- `docs/datenschutz.md`: Im Verzeichnis der Verarbeitungstätigkeiten eine neue Zeile „Anliegen (Ticketsystem)“:
  - Betroffene: Kunden, Mitarbeiter.
  - Daten: Betreff, Beschreibung, Nachrichten, Bezug zu Reservierung und Maschine, Bearbeiter, Zeitpunkte.
  - Rechtsgrundlage: Art. 6 Abs. 1 lit. b, interne Notizen lit. f.
  - Empfänger: wie die übrigen Kundendaten.
  - Löschung laut Entscheidung 12, zunächst manuell.
  - Dazu ein Hinweis bei den technisch-organisatorischen Maßnahmen: interne Notizen nie an Kunden, keine
    Nachrichtentexte im Audit-Log und in Mails.
- `templates/datenschutz.html`: neuer Abschnitt „Anliegen an den Kundenservice (Ticketsystem)“, nur sichtbar mit dem
  neuen Schalter `app.datenschutz.tickets=${DATENSCHUTZ_TICKETS:false}` in `application.properties`.
  - Umsetzung wie `app.datenschutz.google-anmeldung` über den `DatenschutzController`.
  - Inhalt im Ton der vorhandenen Abschnitte: Zweck, Daten, Rechtsgrundlage, Speicherdauer, Hinweis auf
    E-Mail-Benachrichtigungen.
  - Test wie im `DatenschutzIntegrationTest`: ohne Schalter unsichtbar, mit Schalter sichtbar.

**Sicherheit (Muss, alles getestet):**
- Rechte an drei Stellen (Abschnitt 4), fremde Tickets und fremde Reservierungen ergeben 403 mit genau einem
  Audit-Eintrag.
- **Interne Notizen** werden für Kunden **gar nicht erst geladen** (eigene Repository-Methode mit `intern = false`).
  Sie stehen nie in Kundenmails und nie im Kunden-HTML.
- Kunden sehen keine Benutzernamen von Mitarbeitern, keine Priorität und keinen Kanal.
- Benutzertexte nur mit `th:text`, nie mit `th:utext`. Längen prüft der Server (Bean Validation und DB-CHECK).
- CSRF bei allen POST-Anfragen (`th:action` setzt das Token automatisch). Keine Zustandsänderung per GET.
- IDs aus Formularen nie ungeprüft übernehmen: Kunde, Reservierung, Maschine und Bearbeiter prüft immer der Server.
- Nebenläufigkeit über die Zeilensperre (Abschnitt 6).

---

## 16. Barrierefreiheit – Prüfplan (WCAG 2.2 AA)

Bedingungen wie in Prompt-Abschnitt 3.12: axe-core mit den Tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`,
`wcag22aa` und `best-practice` ohne Verstöße, Lighthouse Barrierefreiheit 100 und Best Practices 100, hell und
dunkel, 1280 px und 320 px, 200 % und 400 % Zoom, nur Tastatur, `forced-colors`.

| # | Seite | Rolle und Zustand |
|---|---|---|
| 1 | `/tickets/neu` | Kunde, Sachbearbeitung (Typauswahl) |
| 2 | `/tickets/neu?typ=STOERUNG` | Kunde: leer und nach leerem Absenden (Fehlerliste fokussiert) |
| 3 | `/tickets/neu?typ=WERKSTATT&maschine=…` | Sachbearbeitung |
| 4 | `/tickets` | Kunde mit offenen und abgeschlossenen Anliegen, Kunde ohne Anliegen (leerer Zustand) |
| 5 | `/tickets` | Sachbearbeitung, jede Ansicht des Filters |
| 6 | `/tickets/{id}` | Kunde bei `WARTET_AUF_KUNDE` mit Verlauf, bei `GELOEST` und bei `GESCHLOSSEN` |
| 7 | `/tickets/{id}` | Sachbearbeitung mit interner Notiz und Bearbeitungsbereich, Rückfrage-Dialog geöffnet |
| 8 | `/` | Kunde und Sachbearbeitung mit den neuen Hinweisen |
| 9 | `/reservierungen/{id}` | Kunde und Sachbearbeitung mit den neuen Links |
| 10 | Kopfzeile | Kunde mit 5 Einträgen (alle Breiten). Administrator unverändert, 1241–1280 px ohne waagrechtes Scrollen |
| 11 | `/datenschutz` | mit eingeschaltetem Schalter `DATENSCHUTZ_TICKETS` |
| 12 | `/impressum` | nur wenn die Telefonnummer ausgelagert wurde (Soll in 11.2): unverändert gegenüber vorher |

Besonders beachten:
- **3.2.6 Consistent Help:** „Meine Anliegen“ und das Chatfenster stehen auf allen Seiten an derselben Stelle.
- **3.3.7 Redundant Entry:** Bekanntes wird vorausgefüllt (Reservierung, Kunde) und nicht erneut abgefragt.
- **3.3.8 Accessible Authentication:** kein CAPTCHA.
- **2.5.7 Dragging Movements:** kein Drag & Drop, auch kein Kanban.
- **2.5.8 Target Size:** Zielgrößen mindestens 24 × 24 px.
- **4.1.3 Status Messages:** Erfolgsmeldungen mit `role="status"`, Fehler mit `role="alert"`.
- **1.3.1 Info and Relationships:** Radio-Gruppen in `fieldset`/`legend`.
- **2.4.11 Focus Not Obscured:** Fokus sichtbar und nicht verdeckt.

---

## 17. Tests (Muss)

Alle Tests laufen gegen die Wegwerf-DB mit `./mvnw -B clean verify` (Prompt-Abschnitt 3.11). Testdaten mit Präfix
`test-ticket-`, Audit-Aufräumen in `@AfterTransaction`.

1. **`RolleTest`** erweitert: Abschnitt 4.2.
2. **`RechteMatrixIntegrationTest`**:
   - Ein Ticket `{ticket}` von Kunde B anlegen (der Kunde der Matrix ist Kunde A) und diese Zeilen ergänzen:
     ```
     /tickets                                            | 200 | 200 | 403 | 200
     /tickets/neu                                        | 200 | 200 | 403 | 200
     /tickets/neu?typ=STOERUNG                           | 200 | 200 | 403 | 200
     /tickets/neu?typ=STOERUNG&reservierung={reservierung} | 200 | 200 | 403 | 403
     /tickets/neu?typ=WERKSTATT&maschine={maschine}      | 200 | 200 | 403 | 403
     /tickets/{ticket}                                   | 200 | 200 | 403 | 403
     ```
   - Die Buchhaltung kann auch mit von Hand gebauten POST-Anfragen nichts ändern. Das gilt für jede
     Ticket-POST-Adresse: 403 mit Audit-Eintrag, und der Datenbankstand bleibt unverändert.
3. **`TicketIntegrationTest`** (MockMvc und Service):
   - Kunde legt ein Anliegen an. Es erscheint in seiner Liste, nicht in der Liste von Kunde B. Kunde B erhält beim
     Aufruf 403 mit genau einem Audit-Eintrag.
   - Kunde kann keine internen Typen anlegen (403), keine fremde Kunden-ID mitschicken (403) und keine fremde
     Reservierung (403).
   - Bedingte Pflichtfelder:
     - `RUECKGABE` ohne Reservierung und `WERKSTATT` ohne Maschine ergeben einen Feldfehler.
     - Gehört die Reservierung nicht zum gewählten Kunden, gibt es einen Fehler.
   - Priorität aus den Fragen, und der Kunde kann sie nicht per Parameter setzen.
   - Kanal: Kunde `PORTAL` bzw. `ASSISTENT`, Mitarbeiter `TELEFON` bzw. `INTERN`, und fremde Werte werden ignoriert.
   - **Interne Notiz:**
     - Sie steht nicht im Detail-HTML des Kunden (der Notiztext fehlt) und nicht in einem Mail-Event.
     - Im Mitarbeiter-HTML steht sie mit der Kennzeichnung.
   - Der Benutzername des Mitarbeiters erscheint nicht im Kunden-HTML.
   - Alle Übergänge aus Abschnitt 6 als `@ParameterizedTest` (erlaubt und unzulässig mit 409):
     - Antwort mit „warten“ ergibt `WARTET_AUF_KUNDE`, die Kundenantwort danach `IN_BEARBEITUNG`.
     - Lösen ohne Text ergibt einen Fehler.
     - Wieder öffnen setzt `geloest_am` zurück.
     - Bei `GESCHLOSSEN` ist jede Aktion 409.
   - „Übernehmen“, wenn schon jemand zuständig ist, ergibt 409. „Zuweisen“ an eine Buchhaltung oder ein
     deaktiviertes Konto ergibt 400.
   - **Mail-Events** (`@RecordApplicationEvents`): genau die Fälle aus Abschnitt 12, ohne Nachrichtentext.
   - **Audit:** Anlegen und Änderungen werden protokolliert. Betreff, Beschreibung und Nachrichtentexte stehen nicht
     in `alt`/`neu`.
   - `MaschineService.loeschen` mit vorhandenem Ticket ergibt 409.
4. **`MailServiceTest`** erweitert: Die Ticketvorlage wird gerendert (alle vier Arten), Text- und HTML-Teil,
   ohne Nachrichtentext.
5. **`DatenschutzIntegrationTest`** erweitert: Abschnitt 15.
6. Soll (Teil F): Chat-Tests nach Abschnitt 14.
7. Am Ende: **gesamte Testsuite grün** (bisher 329 Tests plus die neuen).

---

## 18. Dokumentation (Teil G)

- **`docs/ticketsystem.md`** (neu, im Stil von `docs/chatbot-konzept.md`):
  - Entscheidungstabelle (Abschnitt 2)
  - Vorgangsarten
  - Lebenszyklus als ASCII-Diagramm
  - Priorität
  - Datenmodell
  - Rechte
  - Oberfläche und Barrierefreiheit (mit Prüfergebnis)
  - Datenschutz
  - Tests
  - Ausbaustufen 2–4 (Abschnitt 20)
- **`docs/rollen-und-rechte.md`:** neue Berechtigungen, Rechte-Matrix, Tabelle der Tests.
- **`docs/datenschutz.md`:** Abschnitt 15.
- **`docs/chatbot-konzept.md`:** nur wenn Teil F umgesetzt ist (neue Fähigkeiten, der Grundsatz „ändert nichts“
  bleibt).
- **`Projektarbeit/user_stories.md`:** neue Story am Ende, im vorhandenen Format, durch `---` getrennt. Die Haken
  setzt du nur für Kriterien, die nachweislich erfüllt und getestet sind. Das Kriterium zur Barrierefreiheit bleibt
  offen `[ ]`, bis Fynn selbst nachgeprüft hat.

```markdown
## 17. Anliegen melden und bearbeiten (Ticketsystem)

**Als** angemeldeter Kunde
**möchte ich** eine Störung, einen Schaden, eine Reklamation oder eine Frage zu meiner Reservierung online melden und den Bearbeitungsstand verfolgen,
**damit** ich Mängel nachweisbar und unverzüglich anzeigen kann (§ 536c BGB), ohne telefonisch nachfragen zu müssen – und die Sachbearbeitung alle Anliegen an einer Stelle mit Zuständigkeit, Priorität und internen Notizen bearbeitet.

**Akzeptanzkriterien**
- [ ] Kunden melden Anliegen nur für sich selbst und nur zu eigenen Reservierungen und sehen nur eigene Anliegen (serverseitig erzwungen; fremde Datensätze werden abgelehnt und protokolliert)
- [ ] Sachbearbeitung und Administrator sehen alle Tickets, übernehmen und weisen sie zu, ändern die Priorität, antworten Kunden und schreiben interne Notizen
- [ ] Interne Notizen sind für Kunden weder in der Oberfläche noch in E-Mails sichtbar
- [ ] Tickets folgen einem festen Lebenszyklus (Neu → In Bearbeitung ⇄ Wartet auf Kunde → Gelöst → Geschlossen); unzulässige Übergänge werden abgelehnt
- [ ] Die Priorität ergibt sich aus zwei einfachen Fragen an den Kunden und kann von der Sachbearbeitung angepasst werden
- [ ] Mitarbeiter erfassen interne Vorgänge (Rückgabe-Abweichung, Werkstattauftrag) mit Bezug zur Reservierung bzw. Maschine
- [ ] Kunden erhalten E-Mails bei Eingang, Antwort und Lösung – ohne Nachrichtentexte und interne Inhalte
- [ ] Jede Anlage und Änderung steht im Audit-Log, ohne Freitexte (Datenminimierung)
- [ ] Der Hilfe-Assistent verweist auf das vorausgefüllte Meldeformular, legt aber selbst nichts an
- [ ] Alle Ticketseiten sind nach WCAG 2.2 AA barrierefrei (axe-core ohne Verstöße, Lighthouse 100)
- [ ] Rechte, Statusübergänge und Sichtbarkeit sind automatisiert getestet

**Lernfeld:** LF12a – Kundenspezifische Anwendungsentwicklung durchführen (Fachrichtung Anwendungsentwicklung)
**Bündelungsfach:** Gestaltung von IT-Dienstleistungen
**Aufwand (T-Shirt-Größe):** XL (mehr als 16 Std.)

**Labels:** `user-story`, `lernfeld-LF12a`, `fachrichtung-AE`, `size-XL`
```

---

## 19. Abnahmekriterien

- [ ] `007_ticketsystem.sql` läuft nach `schema.sql` und 001–006 mit `ON_ERROR_STOP=1` und ein zweites Mal
      fehlerfrei. Danach läuft `data.sql` fehlerfrei
- [ ] Ein Kunde meldet eine Störung zu seiner Reservierung und sieht sie unter „Meine Anliegen“ mit dem Status
      „Eingegangen“. Bei vorhandener E-Mail-Adresse wird ein Mail-Event `EINGANG` erzeugt
- [ ] Die Sachbearbeitung sieht das Ticket auf der Startseite und in der Liste, übernimmt es, antwortet mit „warten“
      und schreibt eine interne Notiz. Der Kunde sieht die Antwort, aber nicht die Notiz
- [ ] Der Kunde antwortet, das Ticket geht auf „In Bearbeitung“. Die Sachbearbeitung löst es mit Lösungstext. Der
      Kunde öffnet es wieder. Die Sachbearbeitung löst es erneut und schließt es. Danach ist es schreibgeschützt
- [ ] Rückgabe-Abweichung und Werkstattauftrag lassen sich nur von Mitarbeitern anlegen, mit den Pflichtbezügen
- [ ] Buchhaltung: jede Ticketadresse 403 mit Audit-Eintrag. Kunde: fremde Tickets und Reservierungen 403 mit
      Audit-Eintrag
- [ ] Der Administrator hat kein `TICKETS_EIGENE` (Test)
- [ ] Eine Maschine mit Tickets lässt sich nicht löschen (409 mit Meldung)
- [ ] Alle Tests grün. axe und Lighthouse nach Abschnitt 16 erfüllt
- [ ] Doku nach Abschnitt 18 aktualisiert

---

## 20. Nicht im Umfang (spätere Stufen – bitte nicht bauen)

| Stufe | Inhalt |
|---|---|
| 2 – Betrieb | Scheduler, automatisches Schließen nach 7 Tagen, Erinnerungen, Fristen und SLA mit Geschäftszeitenkalender und Eskalation, Status „Wartet auf Dritte“, Anhänge und Fotos nach OWASP, Benachrichtigung der Mitarbeiter per Mail (Gruppenpostfach), Textbausteine, pflegbare Kategorien, weitere Typen (Diebstahl/Verlust, Datenschutzanfrage, Fehler in der Web-App), Auskunftsexport, automatische Löschung |
| 3 – Werkstatt | automatische Wartungs- und Prüftickets aus Intervallen und Betriebsstunden, Prüfarten (UVV, DGUV V3), digitales Rückgabeprotokoll, Kosten und Weiterberechnung, Ablauf für Ersatzgeräte, Ausfallhistorie je Maschine für US 3, Lesezugriff der Buchhaltung |
| 4 – ITIL-Erweiterungen | Problem-Management (bekannter Fehler als FAQ-Eintrag), Change-Management light mit Freigabe durch den Admin, Zufriedenheitsabfrage, Tickets verknüpfen und zusammenführen, QR-Code an der Maschine |
| nie ohne Rückfrage | REST-API für Tickets, öffentliches Kontaktformular, E-Mail-zu-Ticket, neuer Maschinenstatus „Defekt“, automatische Änderung des Maschinenstatus, neunter Menüpunkt für Mitarbeiter, Präfix für Ticketnummern, Speicherung von Chatverläufen |
