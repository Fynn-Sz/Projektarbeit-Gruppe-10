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
| Maschinendaten | „Welches Baujahr hat der Radlader?“ | alle | Hersteller, Baujahr, Standort, Kategorie |
| Meine Reservierungen | „Ist meine Anfrage bestätigt?“ | `RESERVIERUNGEN_EIGENE` | Eigene Reservierungen mit Status und gegebenenfalls Ablehnungsgrund |
| Offene Anfragen | „Wie viele Anfragen sind offen?“ | `RESERVIERUNGEN_FREIGEBEN` | Anzahl und Link zur gefilterten Liste |
| Auswertung | „Buchungen 2026 pro Monat“ | Anzahl: `RESERVIERUNGEN_ALLE_LESEN`, Umsatz: `ABRECHNUNG_EXPORTIEREN` | Tabelle mit Summenzeile und Excel-Download über den bestehenden Export |
| FAQ | „Wie storniere ich?“ | alle | Gepflegter Text, gegebenenfalls mit Platzhaltern |
| Hinweise | Beim Öffnen des Chats | alle | Aktive, zeitlich begrenzte Hinweise, z. B. zur Inventur |
| Nicht verstanden | alles andere | alle | Vorschläge als Schaltflächen und Hinweis auf die Sachbearbeitung |

**Auswertungen** erkennen vier Angaben und fragen fehlende nach:
- Zeitraum: Jahr, Quartal, Monat oder von–bis.
- Untergliederung: Monat, Quartal, Kategorie, Standort, Maschine oder Kunde.
- Kennzahl: Anzahl, Umsatz oder Miettage.
- Status: bestätigt, abgelehnt, storniert oder alle.

## Wie Freitext verstanden wird

1. **Vereinheitlichen:** Kleinschreibung, Umlaute (ä → ae), Satzzeichen entfernen, in Wörter zerlegen.
2. **Angaben herausziehen:**
   - Datum: „3.3.“, „3. März“, „morgen“, „nächste Woche“, „für 4 Tage“, „2026“, „März“, „Q1“.
   - Kategorie, Standort und Maschine: Abgleich mit den Namen aus der Datenbank und mit der Synonymliste.
3. **Fuzzy Matching:** Tippfehler werden über die Damerau-Levenshtein-Distanz erkannt (eigene kleine Klasse `Aehnlichkeit`, keine zusätzliche Bibliothek), z. B. „Bager“ → Bagger, „stronieren“ → stornieren. Erlaubt sind je nach Wortlänge 0, 1 oder 2 Fehler, der erste Buchstabe muss stimmen. Liegen zwei Treffer gleich nah, fragt der Bot nach.
4. **Absicht erkennen:** Jede Absicht hat gewichtete Schlüsselwörter, z. B. „frei“ oder „verfügbar“ für Suche, „kostet“ für Preis, „meine“ für Reservierungen, „Auswertung“ oder „pro Monat“ für Auswertung. Die Absicht mit der höchsten Punktzahl über einer Schwelle gewinnt, sonst greift die FAQ-Suche.
5. **FAQ-Suche:** PostgreSQL-Volltextsuche mit deutscher Wortstamm-Erkennung (`to_tsvector('german', …)`). Nur wenn das nicht reicht, kommt die Trigramm-Erweiterung `pg_trgm` dazu (sie muss auf dem Server einmal aktiviert werden).
6. **Nachfragen:** Fehlt eine Pflichtangabe, fragt der Bot mit Schaltflächen nach. Die bisherigen Angaben stecken in den Schaltflächen selbst (keine Sitzung, kein Speicher) und werden bei jedem Schritt auf dem Server neu geprüft.

## Aufbau

```
ChatController            POST /chat/nachricht (JSON; Schaltfläche = Aktion + Angaben, sonst Freitext)
├─ ChatDrossel            vor dem Controller: höchstens 4 KB je Anfrage, 30 Nachrichten pro Minute
└─ ChatService            Ablauf: Absicht → Rechte prüfen → Handler → nur erlaubte Vorschläge
   ├─ AbsichtsErkennung   gewichtete Stichwörter, Kategorien und Standorte aus der Datenbank
   │  ├─ TextNormalisierer
   │  └─ Stichwort, Aehnlichkeit (Fuzzy Matching)
   ├─ AngabenErkennung    (Stufe 2) Datum, Zeitraum, Maschine
   └─ ChatHandler (Interface, ein Handler pro Absicht – Strategie-Muster)
      ├─ StartHandler            Begrüßung, Smalltalk, „nicht verstanden“
      ├─ ThemenHandler           alle Themen der Rolle
      ├─ FaqHandler              → FaqKatalog (Stufe 4: aus der Datenbank, Volltextsuche, Platzhalter)
      ├─ MaschinenSucheHandler   → bestehende Verfügbarkeitssuche
      ├─ PreisHandler, MaschinenInfoHandler, MeineReservierungenHandler   (Stufe 2)
      └─ OffeneAnfragenHandler, AuswertungHandler                          (Stufe 3)
```

- Jeder Handler meldet, welche Berechtigung er braucht. Der `ChatService` prüft sie auf dem Server, bevor der Handler läuft. Der Bot kann also nie mehr zeigen als die übrige App.
- Antworten bestehen aus Bausteinen: Text, Karten, Tabelle, Schaltflächen, Links. Der Browser stellt sie dar und fügt Text immer als reinen Text ein, nie als HTML.
- Die Nachrichtenlänge ist begrenzt, die Anfragen pro Nutzer und Minute ebenso.

## Datenmodell (Migration `006`)

| Tabelle | Spalten |
|---|---|
| `faq_eintrag` | id, frage, antwort, stichwoerter, aktiv, erstellt_am, geaendert_am |
| `chat_synonym` | id, begriff, bedeutet (z. B. „minibagger“ → Kategorie „Kompaktbagger“), typ |
| `chat_hinweis` | id, text, gueltig_von, gueltig_bis, aktiv |
| `maschine` | neue Spalte `erstellt_am`, für „Welche Maschinen sind neu?“ |

**Platzhalter in FAQ-Texten**, z. B. `{anzahl_maschinen}`, `{anzahl_standorte}`, `{neueste_maschinen}`: Der Bot setzt sie bei jeder Antwort frisch aus der Datenbank ein. Zahlen und Fakten stehen deshalb nie fest im Text.

**Pflege:**
- Neue Berechtigung `FAQ_PFLEGEN` für Administrator und Sachbearbeitung.
- Pflegeseite für FAQ, Synonyme und Hinweise.
- Jede Änderung landet im Änderungsprotokoll.
- Antworttexte nur als reiner Text, höchstens mit Fettdruck und Links.

## Oberfläche

- Chat-Schaltfläche unten rechts auf allen Seiten, nur nach der Anmeldung.
- Beim Öffnen erscheinen die aktiven Hinweise und Startvorschläge für die jeweilige Rolle, z. B. „Maschine finden“ und „Meine Reservierungen“ für Kunden, „Offene Anfragen“ und „Auswertung“ für Mitarbeiter.
- **Barrierefreiheit (WCAG 2.2 AA, umgesetzt in Stufe 1):**
  - Modaler Dialog (`<dialog>` mit `showModal()`): Die Seite dahinter ist gesperrt, der Fokus springt beim Öffnen ins Eingabefeld, Escape oder „Schließen“ beenden den Dialog, danach steht der Fokus wieder auf „Hilfe-Assistent“.
  - Der Verlauf hat `role="log"`: Neue Nachrichten werden vorgelesen, ohne den Fokus zu verschieben. Jede Nachricht beginnt mit einer unsichtbaren Überschrift „Sie:“ bzw. „Assistent:“.
  - Vorschläge sind echte Schaltflächen. Nach der Wahl bleibt der Fokus auf der gewählten Schaltfläche, die als „(gewählt)“ markiert wird. Ältere Vorschläge werden gesperrt, Tab führt direkt zu den neuen.
  - Links nennen ihr Ziel eindeutig, z. B. „Diese Maschine reservieren: Minibagger“.
  - Der schwebende Knopf verdeckt keinen Fokus (2.4.11): `scroll-padding-bottom` und Abstand am Seitenende.
  - Zoom bis 400 % ohne waagrechtes Scrollen (ganzseitig ab 40em Breite, bei wenig Höhe scrollt das ganze Fenster), Textabstände nach 1.4.12, Zielgrößen ab 24 px.
  - Hell- und Dunkelmodus, erhöhter Kontrast, Windows-Kontrastmodus (forced colors), reduzierte Bewegung; beim Drucken ausgeblendet.
  - Geprüft mit axe-core 4.14 in allen Chat-Zuständen und Rollen und mit Lighthouse 12 (Barrierefreiheit 100), dazu Tastatur, Fokus und Zoom automatisiert.
- Hinweis im Fenster: „Automatischer Hilfe-Assistent – verbindlich sind nur Bestätigungen unserer Sachbearbeitung. Der Verlauf wird nicht gespeichert.“

## Datenschutz

- Verarbeitung nur auf dem eigenen Server, kein Auftragsverarbeiter und keine Übermittlung in Drittländer.
- Chatverläufe werden nicht gespeichert, weder auf dem Server noch im Browser. Der Assistent merkt sich nichts: Die bisherige Auswahl (z. B. Kategorie) steckt in den Schaltflächen und wird bei jedem Schritt neu geprüft.
- Nur für die Begrenzung (30 Nachrichten pro Minute) zählt der Server Zeitpunkte je Benutzer, nur im Arbeitsspeicher und höchstens eine Minute lang.
- Der AI Act gilt nicht, weil es kein KI-System ist (reine, von Menschen festgelegte Regeln).
- Datenschutzerklärung: Abschnitt „Hilfe-Assistent (Chat)“ ist live (ersetzt den vorbereiteten KI-Abschnitt), siehe [datenschutz.md](datenschutz.md).

## Stufen

1. **Grundversion (umgesetzt):** Chatfenster, Schaltflächen, geführte Maschinensuche (Kategorie, Standort, Zeitraum, Treffer mit Preis und Reservierungslink), feste FAQ-Antworten je Rolle, Rechteprüfung auf dem Server mit Audit-Log für manipulierte Anfragen, Begrenzung auf 30 Nachrichten pro Minute, Datenschutzerklärung, Tests. Dazu schon einfacher Freitext: Normalisierung, Stichwörter und Fuzzy Matching (Tippfehler), Kategorien und Standorte aus der Datenbank.
2. **Freitext:** Datums- und Zeitraumerkennung („nächste Woche“, „vom 3. bis 5. März“), Nachfragen, Preis, Maschinendaten, eigene Reservierungen.
3. **Mitarbeiter:** offene Anfragen, Auswertungen mit Tabelle und Excel.
4. **Pflege:** Migration 006, FAQ, Synonyme und Hinweise in der Datenbank, Pflegeseite, Platzhalter, Anlagedatum für Maschinen, Anpassung der Datenschutzerklärung.

Jede Stufe ist für sich lauffähig und getestet.

## Tests

- **Absichtserkennung:** Tabelle aus Beispielsatz, erwarteter Absicht und erwarteten Angaben, auch mit Tippfehlern.
- **Rechte:** Jede Rolle gegen jeden Handler. Ein Kunde bekommt keine Auswertung und keine fremden Reservierungen.
- **Ohne Anmeldung:** Die Chat-Schnittstelle antwortet nicht, das Chatfenster fehlt.
- **Auswertung:** Monatssummen auf Testdaten stimmen mit dem Abrechnungsexport überein.
- **Sicherheit:** Schadcode in Nachrichten und FAQ-Texten wird nicht als HTML ausgeführt.
