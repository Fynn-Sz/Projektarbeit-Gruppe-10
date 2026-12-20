# Konzept: Hilfe-Assistent (Chatbot)

User Story 16 in `user_stories.md`. Stand: Dezember 2026.

## Entscheidungen

| Frage | Entscheidung | Begründung |
|---|---|---|
| KI oder Regeln? | **Regelbasiert**, ohne externe KI-Dienste | Keine API-Kosten, keine Daten an Dritte, kein AI Act, Antworten nachvollziehbar und testbar |
| Wer darf ihn nutzen? | **Nur angemeldete Nutzer**, alle Rollen | Antworten hängen von der Rolle ab; ein offener Bot wäre Angriffsfläche |
| Darf er etwas ändern? | **Nein.** Er liest und verlinkt nur | Buchen und Stornieren laufen weiter über die bestehenden Formulare mit allen Prüfungen |
| Werden Chats gespeichert? | **Nein.** Weder in der Datenbank noch im Änderungsprotokoll | Datenminimierung |
| Woher kommen Fakten? | **Immer live aus der Datenbank** | Antworten veralten nicht, wenn neue Maschinen oder Buchungen dazukommen |

Später kann eine KI eingehängt werden, ohne Umbau, z. B. nur zum Verstehen des Freitexts. Die Fakten kämen weiter aus der Datenbank. Dann müssen Datenschutzerklärung und KI-Hinweis angepasst werden (siehe [datenschutz.md](datenschutz.md)).

## Fähigkeiten (Absichten)

| Absicht | Beispiel | Rolle bzw. Recht | Antwort |
|---|---|---|---|
| Maschine suchen | „Welche Bagger sind vom 3. bis 5. März in Köln frei?“ | alle | Karten mit Maschine, Preis und Knopf „Anfragen“, der das Formular vorausfüllt |
| Preis schätzen | „Was kostet der Minibagger für 4 Tage?“ | alle | Tagesmietpreis × Tage, als unverbindlich gekennzeichnet |
| Maschinendaten | „Welches Baujahr hat der Radlader?“ | alle | Kategorie, Standort, Hersteller, Baujahr, Preis, Status; Mitarbeiter mit `STAMMDATEN_LESEN` zusätzlich Betriebsstunden, Wartung, Garantie und Links zum Bearbeiten bzw. zur Historie |
| Reservierungsstatus | „Ist meine Anfrage bestätigt?“, „Status von #12“ | `RESERVIERUNGEN_EIGENE` (nur eigene) oder `RESERVIERUNGEN_ALLE_LESEN` (jede, über die Nummer) | Karten mit Zeitraum, Standort, Status, Ablehnungsgrund und voraussichtlichem Preis, Link zur Detailseite |
| Offene Anfragen | „Wie viele offene Anfragen gibt es?“ | `RESERVIERUNGEN_ALLE_LESEN` | Anzahl, die 5 am längsten wartenden mit Wartezeit, Link zur gefilterten Liste; mit `RESERVIERUNGEN_FREIGEBEN` der Hinweis, wo entschieden wird |
| Auswertung | „Buchungen 2026 pro Monat“ | Anzahl und Miettage: `RESERVIERUNGEN_ALLE_LESEN`, Umsatz: zusätzlich `ABRECHNUNG_EXPORTIEREN` | Tabelle mit Summenzeile und Excel-Download (`/auswertung/export`, protokolliert) |
| Anliegen melden | „Mein Bagger springt nicht an“, „Schaden melden“ | `TICKETS_EIGENE` oder `TICKETS_ALLE_BEARBEITEN` | Passender Direktlink auf das vorausgefüllte Formular (`/tickets/neu?typ=…&kanal=ASSISTENT`, bei Störung/Schaden mit Notfallhinweis 112) – legt selbst nichts an |
| Anliegen / Tickets | „Status von meinem Anliegen“, „Offene Tickets“ | `TICKETS_EIGENE` (nur eigene Anzahl) oder `TICKETS_ALLE_LESEN` (offene & unzugewiesene) | Kurzübersicht mit Anzahl und Link auf `/tickets` bzw. `/tickets?ansicht=offen` (keine Freitexte im Chat) |
| Häufige Fragen | „Wie storniere ich?“ | je Frage gepflegte Zielgruppen | Gepflegter Text mit Schritten und Links, Platzhalter mit aktuellen Werten |
| Hinweise | Beim Öffnen des Chats | alle | Gültige, zeitlich begrenzte Hinweise, z. B. zur Inventur |
| Nicht verstanden | alles andere | alle | Beispiele, Vorschläge als Schaltflächen und Hinweis auf die Sachbearbeitung (für Kunden zusätzlich Link auf `/tickets/neu?kanal=ASSISTENT`) |

**Auswertungen** erkennen drei Angaben und fragen fehlende mit Schaltflächen nach:
- Zeitraum: Jahr („2026“, „letztes Jahr“), Quartal („1. Quartal 2026“, „letztes Quartal“), Monat („im März“, „letzten Monat“), „seit 1.10.“ oder von–bis; höchstens 366 Tage, wie die Abrechnung.
- Gliederung: pro Monat, Quartal, Kategorie, Standort, Maschine, Kunde oder nur die Gesamtsumme.
- Status: bestätigt (Standard), angefragt, abgelehnt, storniert oder alle.

Gezählt werden Reservierungen und Miettage im Zeitraum. Monate und Quartale erscheinen auch ohne Buchung (Zeile mit 0). Eine Reservierung über einen Monatswechsel steht in beiden Monaten, in der Summe aber einmal. Der Umsatz rechnet wie die Abrechnung (gespeicherter Tagespreis × Miettage im Zeitraum, netto) und stimmt mit deren Summe überein; es gibt ihn nur für bestätigte Reservierungen.

## Wie Freitext verstanden wird

1. **Vereinheitlichen:** Kleinschreibung, Umlaute (ä → ae), Satzzeichen entfernen, in Wörter zerlegen.
2. **Angaben herausziehen:**
   - Datum (`DatumsErkennung`): „morgen“, „am Freitag“, „3.3.“, „3. März“, „vom 3. bis 5. März“, „nächste Woche“, „am Wochenende“, „ab Montag für 3 Tage“, „für 4 Tage“; für Auswertungen auch „2026“, „letzten Monat“, „Q1“, „seit 1.10.“. Bei der Suche liegen Angaben ohne Jahr in der Zukunft, bei Auswertungen in der Vergangenheit.
   - Kategorie, Standort und Maschine: Abgleich mit den Namen aus der Datenbank (auch Teile wie „Minibagger“ in „Minibagger CAT 301.7“ oder die Inventarnummer).
   - Eigene Begriffe aus der Pflege, z. B. „Hebebühne“ → Kategorie Arbeitsbühne, „GT“ → Standort Gütersloh, „Tagessatz“ → Wort „Tagesmiete“.
   - Reservierungsnummer: „#12“, „Nr. 12“, „Reservierung 12“ (nicht „Anfrage 3. März“).
3. **Fuzzy Matching:** Tippfehler werden über die Damerau-Levenshtein-Distanz erkannt (eigene kleine Klasse `Aehnlichkeit`, keine zusätzliche Bibliothek), z. B. „Bager“ → Bagger, „stronieren“ → stornieren. Erlaubt sind je nach Wortlänge 0, 1 oder 2 Fehler, der erste Buchstabe muss stimmen.
4. **Absicht erkennen:** Jede Absicht und jede häufige Frage hat gewichtete Stichwörter, z. B. „frei“ für Suche, „kostet“ für Preis, „bestätigt“ für den Reservierungsstatus, „Auswertung“ oder „pro Monat“ für Auswertung. Erkannte Angaben geben Zusatzpunkte (eine Maschine macht „Was kostet …“ zur Preisfrage, ein Zeitraum in der Vergangenheit „Buchungen 2026“ zur Auswertung). Die höchste Punktzahl ab 2 Punkten gewinnt; bei Gleichstand die zuerst geprüfte Absicht.
5. **Häufige Fragen:** Dieselben Stichwörter, gepflegt je Frage: `storn*:3` (Wortanfang, Gewicht 3), `=neu:2` (nur genau dieses Wort), `kontakt` (Gewicht 2). Es zählen nur Fragen, die die Rolle sehen darf. Eine Datenbank-Volltextsuche ist dafür nicht nötig.
6. **Nachfragen:** Fehlt eine Pflichtangabe, fragt der Bot mit Schaltflächen nach. Die bisherigen Angaben stecken in den Schaltflächen selbst (keine Sitzung, kein Speicher) und werden bei jedem Schritt auf dem Server neu geprüft.

## Aufbau

```
ChatController            POST /chat/nachricht (JSON; Schaltfläche = Aktion + Angaben, sonst Freitext)
├─ ChatDrossel            vor dem Controller: höchstens 4 KB je Anfrage, 30 Nachrichten pro Minute
└─ ChatService            Ablauf: Absicht → Rechte prüfen → Handler → nur erlaubte Vorschläge
   ├─ AbsichtsErkennung   gewichtete Stichwörter, Namen aus der Datenbank, Zusatzpunkte für erkannte Angaben
   │  ├─ TextNormalisierer, Stichwort, Aehnlichkeit (Fuzzy Matching)
   │  ├─ DatumsErkennung       Datum, Zeitraum, Dauer
   │  └─ SynonymKatalog        eigene Begriffe aus der Datenbank (Zwischenspeicher)
   └─ ChatHandler (Interface, ein Handler pro Absicht – Strategie-Muster)
      ├─ StartHandler            Begrüßung, Hinweise, Smalltalk, „nicht verstanden“
      ├─ ThemenHandler           Beispielsätze und alle Fragen der Rolle
      ├─ FaqHandler              → FaqKatalog (aus der Datenbank, Zwischenspeicher) und Platzhalter
      ├─ MaschinenSucheHandler   → bestehende Verfügbarkeitssuche
      ├─ PreisHandler, MaschinenInfoHandler, ReservierungenHandler
      ├─ TicketMeldenHandler, TicketsHandler → Verweis auf Ticketformular bzw. Ticketliste (ändert nichts)
      └─ OffeneAnfragenHandler, AuswertungHandler → AuswertungService (auch Excel-Export)

AssistentPflegeController   /assistent: Fragen, Begriffe, Hinweise (CHAT_PFLEGEN)
└─ AssistentPflegeService   prüft, speichert, protokolliert, meldet „AssistentGeaendert“
```

- **Zwischenspeicher:** Fragen und Begriffe liest der Assistent höchstens alle 60 Sekunden aus der Datenbank. Nach einer Änderung in der Pflege leert das Ereignis `AssistentGeaendert` beide Zwischenspeicher, sobald die Transaktion gespeichert ist – die Änderung wirkt also sofort, ein Fehler mit Rollback dagegen nicht. Hinweise, Maschinen, Preise und Reservierungen werden bei jeder Antwort frisch gelesen.

- Jeder Handler meldet, welche Berechtigung er braucht, und prüft zusätzlich die Angaben (z. B. gehört Reservierung 12 diesem Kunden? darf die Rolle diese Frage sehen?). Der `ChatService` prüft beides auf dem Server, bevor der Handler läuft, und zeigt nur Vorschläge, die der Benutzer auch ausführen darf. Der Bot kann also nie mehr zeigen als die übrige App. Eine fremde Reservierungsnummer ergibt dieselbe Antwort wie eine, die es nicht gibt.
- Kommt eine nicht erlaubte Aktion von einer Schaltfläche, war die Anfrage manipuliert: Sie wird als `ZUGRIFF_VERWEIGERT` protokolliert (nur Aktion und Benutzer, nie der Text). Bei Freitext nicht – da kann sich jeder vertippen.
- Antworten bestehen aus Bausteinen: Text, Karten, Tabelle, Schaltflächen, Links. Der Browser stellt sie dar und fügt Text immer als reinen Text ein, nie als HTML.
- Die Nachrichtenlänge ist begrenzt, die Anfragen pro Nutzer und Minute ebenso.

## Datenmodell (Migration `006`)

| Tabelle | Spalten |
|---|---|
| `chat_faq` | id, frage (eindeutig), antwort, schritte, links („Text \| /adresse“, eine Zeile je Link), stichwoerter, reihenfolge, auf_start, suche_anbieten, aktiv, erstellt_am, geaendert_am |
| `chat_faq_zielgruppe` | faq_id, rolle – welche Rollen eine Frage sehen |
| `chat_synonym` | id, begriff (ein Wort, eindeutig) und genau eins von kategorie_id, standort_id oder ersatz (anderes Wort) |
| `chat_hinweis` | id, text, gueltig_von, gueltig_bis, erstellt_am, geaendert_am |
| `maschine` | neue Spalte `erstellt_am` für „Welche Maschinen sind neu?“; bestehende Maschinen bleiben bewusst leer (sonst wären am Tag der Migration alle „neu“) |

Die Migration bringt 16 häufige Fragen mit (vorher fest im Code), `db/data.sql` ein paar Beispielbegriffe. Sie lässt sich gefahrlos mehrfach einspielen.

**Platzhalter in Antworten und Schritten:** `{anzahl_maschinen}`, `{anzahl_verfuegbar}`, `{anzahl_kategorien}`, `{kategorien}`, `{anzahl_standorte}`, `{standorte}`, `{neue_maschinen}` (letzte 30 Tage) und `{heute}`. Der Bot setzt sie bei jeder Antwort frisch aus der Datenbank ein; Zahlen und Fakten stehen deshalb nie fest im Text. Unbekannte Platzhalter lehnt die Pflegeseite ab.

**Pflege (`/assistent`, Menüpunkt „Assistent“):**
- Neue Berechtigung `CHAT_PFLEGEN` für Administration und Sachbearbeitung; URL-Regel und `@PreAuthorize` am Service.
- Drei Bereiche: befristete Hinweise (Status „Wird angezeigt“, „Geplant“, „Abgelaufen“; höchstens ein Jahr), häufige Fragen (mit Zielgruppen, Stichwörtern, Reihenfolge, „auf der Startseite“, „Suche anbieten“, aktiv) und eigene Begriffe.
- Geprüft wird auf dem Server: Pflichtfelder und Längen, doppelte Fragen und Begriffe, Platzhalter, Stichwörter (nur Buchstaben und Ziffern), höchstens 12 Schritte und 5 Links, Links nur innerhalb der Anwendung (`/…`, nicht `//…` oder `javascript:`), Begriffe nicht gleich einem Kategorie- oder Standortnamen. Fehler stehen am Feld und in der Fehlerliste oben.
- Jede Änderung landet mit altem und neuem Stand im Änderungsprotokoll (`chat_faq`, `chat_synonym`, `chat_hinweis`). Unverändert gespeichert ergibt keinen Eintrag.
- Texte erscheinen überall nur als Text, nie als HTML.

## Oberfläche

- Chat-Schaltfläche unten rechts auf allen Seiten, nur nach der Anmeldung.
- Beim Öffnen erscheinen die aktiven Hinweise und Startvorschläge für die jeweilige Rolle, z. B. „Maschine finden“ und „Meine Reservierungen“ für Kunden, „Offene Anfragen“ und „Auswertung“ für Mitarbeiter.
- **Barrierefreiheit (WCAG 2.2 AA, Stufe 1 bis 4):**
  - Modaler Dialog (`<dialog>` mit `showModal()`): Die Seite dahinter ist gesperrt, der Fokus springt beim Öffnen ins Eingabefeld, Escape oder „Schließen“ beenden den Dialog, danach steht der Fokus wieder auf „Hilfe-Assistent“.
  - Der Verlauf hat `role="log"`: Neue Nachrichten werden vorgelesen, ohne den Fokus zu verschieben. Jede Nachricht beginnt mit einer unsichtbaren Überschrift „Sie:“ bzw. „Assistent:“.
  - Vorschläge sind echte Schaltflächen. Nach der Wahl bleibt der Fokus auf der gewählten Schaltfläche, die als „(gewählt)“ markiert wird. Ältere Vorschläge werden gesperrt, Tab führt direkt zu den neuen.
  - Links nennen ihr Ziel eindeutig, z. B. „Diese Maschine reservieren: Minibagger“.
  - Der schwebende Knopf verdeckt keinen Fokus (2.4.11): `scroll-padding-bottom` und Abstand am Seitenende.
  - Zoom bis 400 % ohne waagrechtes Scrollen (ganzseitig ab 40em Breite, bei wenig Höhe scrollt das ganze Fenster), Textabstände nach 1.4.12, Zielgrößen ab 24 px.
  - Hell- und Dunkelmodus, erhöhter Kontrast, Windows-Kontrastmodus (forced colors), reduzierte Bewegung; beim Drucken ausgeblendet.
  - Karten (Reservierungen, offene Anfragen, Preis) haben ihre Überschrift als Namen; der Status steht als Text da, nicht nur als Farbe, der Ablehnungsgrund mit. Befristete Hinweise werden als „Hinweis:“ vorgelesen, das Warnsymbol ist ausgeblendet.
  - Auswertungen sind echte Datentabellen: Überschrift (`caption`), Spalten- und Zeilenköpfe (`th` mit `scope`), Summe im Tabellenfuß, Zahlen rechtsbündig. Ist die Tabelle breiter als das Fenster (z. B. 320 px mit Umsatzspalte), wird ihr Rahmen zur benannten Region, ist per Tab erreichbar und mit den Pfeiltasten scrollbar (1.4.10, 2.1.1); sonst bleibt er aus der Tab-Reihenfolge.
  - Der Excel-Download heißt „Als Excel-Datei herunterladen“, hat das `download`-Attribut und ein eigenes Symbol; die Seite bleibt offen.
  - Pflegeseiten (`/assistent`): eine `h1`, je Bereich eine `h2`, Tabellen mit Überschrift und benanntem Scrollrahmen („Tabelle: …“), Löschen-Schaltflächen nennen den Eintrag und fragen in einem modalen Dialog nach (Escape bricht ab, Fokus zurück). Formulare: jedes Feld beschriftet, Hilfetexte und Fehler über `aria-describedby`, `aria-invalid`, Fehlerliste mit Sprunglinks bekommt nach dem Absenden den Fokus; die Zielgruppen-Kästchen sind eine `fieldset`-Gruppe mit gemeinsamer Fehlermeldung.
  - Kopfzeile: Mit dem Menüpunkt „Assistent“ hat der Administrator acht Einträge – ab 1241 px stehen sie für Mitarbeiter mit etwas engeren Abständen in einer Zeile, darunter im aufklappbaren Menü.
  - Breite Tabellen auf allen Seiten: Ein per Tastatur fokussiertes Element im Scrollrahmen wird ganz ins Bild geschoben (2.4.11, `app.js`).
  - Geprüft mit axe-core 4.14 (71 Läufe in allen Chat-Zuständen, Rollen und Pflegeseiten, hell/dunkel/erhöhter Kontrast, 320 px) und Lighthouse 12 (29 Läufe, Barrierefreiheit und Best Practices jeweils 100), dazu 162 automatisierte Prüfungen zu Tastatur, Fokus, Zoom, Textabständen und Kontrastmodus – ohne Verstöße gegen AA. Offen ist nur die AAA-Regel 2.4.12 (Fokus teilweise vom schwebenden Knopf verdeckt, bei 320 px).
  - Noch von Hand zu prüfen: VoiceOver/NVDA, Safari und Firefox, echtes Handy.
- Hinweis im Fenster: „Automatischer Hilfe-Assistent – verbindlich sind nur Bestätigungen unserer Sachbearbeitung. Der Verlauf wird nicht gespeichert.“

## Datenschutz

- Verarbeitung nur auf dem eigenen Server, kein Auftragsverarbeiter und keine Übermittlung in Drittländer.
- Chatverläufe werden nicht gespeichert, weder auf dem Server noch im Browser. Der Assistent merkt sich nichts: Die bisherige Auswahl (z. B. Kategorie) steckt in den Schaltflächen und wird bei jedem Schritt neu geprüft.
- Nur für die Begrenzung (30 Nachrichten pro Minute) zählt der Server Zeitpunkte je Benutzer, nur im Arbeitsspeicher und höchstens eine Minute lang.
- Der AI Act gilt nicht, weil es kein KI-System ist (reine, von Menschen festgelegte Regeln).
- Kunden erfahren nur etwas über eigene Reservierungen. Auswertungen und ihr Excel-Download nur für Mitarbeiter mit Leserecht auf alle Reservierungen; jeder Download wird protokolliert.
- Datenschutzerklärung: Abschnitt „Hilfe-Assistent (Chat)“ ist live und beschreibt auch Reservierungsauskunft, Auswertungen und Pflege, siehe [datenschutz.md](datenschutz.md).

## Stufen

1. **Grundversion (umgesetzt):** Chatfenster, Schaltflächen, geführte Maschinensuche (Kategorie, Standort, Zeitraum, Treffer mit Preis und Reservierungslink), feste FAQ-Antworten je Rolle, Rechteprüfung auf dem Server mit Audit-Log für manipulierte Anfragen, Begrenzung auf 30 Nachrichten pro Minute, Datenschutzerklärung, Tests. Dazu schon einfacher Freitext: Normalisierung, Stichwörter und Fuzzy Matching (Tippfehler), Kategorien und Standorte aus der Datenbank.
2. **Freitext (umgesetzt):** Datums- und Zeitraumerkennung („nächste Woche“, „vom 3. bis 5. März“), Nachfragen, Preisschätzung, Maschinendaten, Reservierungsstatus.
3. **Mitarbeiter (umgesetzt):** offene Anfragen, Auswertungen mit Tabelle und Excel-Download.
4. **Pflege (umgesetzt):** Migration 006 mit häufigen Fragen, eigenen Begriffen und Hinweisen in der Datenbank, Pflegeseite, Platzhalter, Anlagedatum für Maschinen, Datenschutzerklärung.

**Vor dem Einspielen auf dem Server:** erst `db/migrationen/006_hilfe_assistent.sql` ausführen, dann die neue Version starten – ohne die Tabellen startet die Anwendung nicht (`ddl-auto=none`).

Jede Stufe ist für sich lauffähig und getestet.

## Tests

- **Absichtserkennung** (`AbsichtsErkennungTest`): feste Beispielsätze gegen die ausgelieferten Daten mit erwarteter Absicht und Angaben, auch mit Tippfehlern, eigenen Begriffen und je Rolle; „heute“ ist fest der 17.12.2026.
- **Datumserkennung** (`DatumsErkennungTest`): 53 Beispiele für Suche und Auswertung, Dauer, kein Datum und Unsinn ohne Absturz.
- **Rechte** (`ChatIntegrationTest`, `ChatDatenIntegrationTest`, `RechteMatrixIntegrationTest`): jede Rolle gegen die Handler und Seiten. Ein Kunde bekommt keine Auswertung und keine fremden Reservierungen; manipulierte Schaltflächen stehen im Audit-Log.
- **Ohne Anmeldung:** Die Chat-Schnittstelle antwortet nicht, das Chatfenster fehlt, Pflege und Excel-Download leiten zur Anmeldung.
- **Auswertung** (`AuswertungIntegrationTest`): Monate mit 0, Monatswechsel einmal in der Summe, Quartale zugeschnitten, Umsatz gleich Abrechnungssumme und nur mit Abrechnungsrecht, Excel mit Werten statt Formeln, Audit-Eintrag.
- **Pflege** (`AssistentPflegeIntegrationTest`, `AssistentAktualisierungIntegrationTest`): Anlegen, Ändern, Löschen mit Audit, Fehlermeldungen am Feld, Wirkung im Chat, sofortige Aktualisierung nach dem Speichern.
- **Sicherheit:** Schadcode in Nachrichten und gepflegten Texten wird nicht als HTML ausgeführt; Links nur innerhalb der Anwendung; Kundennamen werden in Excel nie zur Formel.
