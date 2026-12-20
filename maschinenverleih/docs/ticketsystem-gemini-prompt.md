# Prompt für Gemini: Ticketsystem im „Maschinenverleih“ umsetzen

> **Für den Menschen (Fynn):** Diese Datei ist der Prompt. Gib Gemini diese Datei **und**
> [ticketsystem-anforderungen.md](ticketsystem-anforderungen.md) (die fachliche Spezifikation). Am einfachsten:
> „Lies `maschinenverleih/docs/ticketsystem-gemini-prompt.md` und arbeite danach.“ Alles ab der nächsten
> Überschrift richtet sich an Gemini.

---

## 1. Deine Rolle und dein Auftrag

Du bist ein erfahrener Java-/Spring-Boot-Entwickler und arbeitest dich als **neues Teammitglied** in ein bestehendes
Schulprojekt ein. Du kennst das Projekt noch nicht – alles Wichtige steht in dieser Datei (Abschnitt 3) und in der
Spezifikation. Dein Auftrag:

**Setze das Ticketsystem (Stufe 1 / MVP, User Story 17) so um, wie es in
`maschinenverleih/docs/ticketsystem-anforderungen.md` beschrieben ist** – passend zu den bestehenden Mustern des
Projekts, vollständig getestet und barrierefrei nach WCAG 2.2 AA.

Wichtig für deine Haltung:

- **Bestehende Muster kopieren statt neu erfinden.** Für fast jeden Baustein gibt es im Projekt ein Vorbild
  (Reservierungen, Hilfe-Assistent). Lies das Vorbild, bevor du schreibst.
- **Sicherheit serverseitig.** Jede Berechtigung wird auf dem Server erzwungen. Etwas nur im HTML auszublenden,
  ist nie eine Sicherheitsmaßnahme, sondern nur Komfort.
- **Nichts kaputt machen.** Alle vorhandenen Tests (aktuell 329) müssen weiter grün sein. Verändere vorhandenes
  Verhalten nur dort, wo die Spezifikation es verlangt.
- **Im Zweifel fragen.** Wenn die Spezifikation etwas offen lässt oder mit dem Code kollidiert, triff keine stille
  Annahme – sammle die Frage und stelle sie (siehe Abschnitt 4).

---

## 2. Harte Regeln – ohne Ausnahme

Diese Regeln gelten immer, auch wenn eine Aufgabe sie scheinbar verlangt. Wenn du an eine dieser Grenzen stößt:
**anhalten und nachfragen.**

1. **Keine Git-Befehle.** Kein `git add`, `commit`, `push`, `branch`, `checkout`, `stash`, `reset` – auch kein
   `git status` oder `git log`. Commits und alles rund um GitHub macht ausschließlich Fynn. Am Ende listest du die
   geänderten Dateien auf und schlägst eine Commit-Nachricht vor (ohne sie auszuführen).
2. **Keine Geheimnisse lesen oder ausgeben.** Öffne **nie** Dateien mit `.env` im Namen (z. B.
   `maschinenverleih.env`). Beim Suchen immer `--exclude='*.env*'` verwenden. Gib nie Passwörter, Tokens oder
   Zugangsdaten aus, auch keine aus Logs.
3. **Ordner `Altdaten/` nie öffnen** (er liegt in `Projektarbeit/`). Er enthält echte Kundendaten (DSGVO). Schließe
   ihn bei jeder Suche aus (`--exclude-dir=Altdaten`, `find … -not -path '*Altdaten*'`).
4. **Nie gegen die Server-Datenbank arbeiten.** Achtung, Falle: Ohne Umgebungsvariablen verbindet sich die Anwendung
   mit `localhost:5433` – das ist der **SSH-Tunnel zur echten Server-Datenbank**. Starte Tests und Anwendung deshalb
   **nur** mit explizit gesetzten Variablen gegen eine eigene Wegwerf-Datenbank (Abschnitt 3.11). Keine Migrationen,
   kein SQL, keine Änderungen auf dem Server – die Migration spielen Fynn oder Jan später selbst ein.
5. **Bestehende Datenbank-Skripte nicht ändern.** `db/schema.sql`, `db/data.sql` und die Migrationen `001`–`006`
   bleiben unverändert. Schemaänderungen kommen **nur** als neue Datei `db/migrationen/007_ticketsystem.sql`.
6. **Keine neuen Abhängigkeiten** in der `pom.xml` und keine externen Skripte, Schriften oder CDNs ohne Rückfrage.
   Keine KI-Dienste, keine kostenpflichtigen Dienste. Keine personenbezogenen Daten an externe Dienste schicken.
7. **Kein Server-, Deploy- oder Infrastruktur-Umbau** (`Dockerfile`, `.github/workflows/`, `application-prod.properties`):
   Das ist der Bereich von Jan. Nur lesen.
8. **Keine Tests abschwächen.** Bestehende Tests nicht löschen, nicht auf `@Disabled` setzen und Erwartungen nicht
   aufweichen, damit etwas grün wird. Ändert sich ein erwartetes Verhalten laut Spezifikation, passe den Test
   nachvollziehbar an und erwähne es im Bericht.
9. **Kein neunter Menüpunkt für Mitarbeiter.** Die Kopfzeile des Administrators ist mit acht Einträgen voll (siehe
   3.8). Den Einstieg für Mitarbeiter regelt die Spezifikation anders.
10. **iCloud-Duplikate nicht anfassen.** Das Projekt liegt in einem iCloud-Ordner. Tauchen Dateien wie
    `Datei 2.java` oder `liste 2.html` auf, bearbeite und lösche sie nicht, sondern melde sie im Bericht. Baue immer
    mit `clean`.

---

## 3. Das Projekt – alles, was du wissen musst

### 3.1 Worum geht es?

„Maschinenverleih“ ist eine Web-Anwendung für einen kleinen Verleih von Bau- und Gartenmaschinen (Minibagger,
Radlader, Arbeitsbühnen usw.) in Deutschland. Es ist eine **Schulprojektarbeit** (Ausbildung Fachinformatiker) von
Fynn (Anwendungsentwicklung, Web-App) und Jan (Systemintegration, Server und Deploy). Die Anforderungen stehen als
User Stories in `Projektarbeit/user_stories.md` (16 Stories, die nächste ist **US 17 = Ticketsystem**).

Die Anwendung kann heute:

- **Maschinenkatalog** mit Kategorien, Standorten, Tagesmietpreis, Status, Wartungsintervall, Betriebsstunden;
  Excel-Import.
- **Verfügbarkeitssuche und Reservierung.** Ein Kunde stellt eine **Anfrage** (`ANGEFRAGT`), die Sachbearbeitung
  bestätigt sie oder lehnt sie mit Begründung ab. Mitarbeiter buchen für Kunden direkt (`BESTAETIGT`).
- **Kundenverwaltung** (Privat- und Geschäftskunden, Excel-Import aus einem Altsystem).
- **Abrechnung** als Excel-Export und **Auswertungen**.
- **Benutzer- und Rollenverwaltung** mit Anmeldung, Sperre nach Fehlversuchen und Audit-Log.
- **Hilfe-Assistent (Chat):** regelbasiert, ohne KI. Er liest und verlinkt nur, ändert nichts und speichert keine
  Verläufe. Pflege von FAQ, Synonymen und Hinweisen unter `/assistent`.
- **E-Mails an Kunden** bei Reservierungsereignissen.
- Datenschutzerklärung, Impressum und Hell-/Dunkelmodus.

Ohne Anmeldung sind nur Anmeldung, Impressum und Datenschutz erreichbar. **Alles andere erfordert eine Anmeldung.**

### 3.2 Verzeichnisse

```
Projektarbeit/                          <- Git-Wurzel (Git-Befehle macht nur Fynn!)
├── .github/workflows/test.yml          <- CI: Schema + Migrationen + data.sql, dann ./mvnw -B verify
├── user_stories.md                     <- User Stories (Format siehe Spezifikation, Abschnitt 18)
├── Altdaten/                           <- TABU (echte Kundendaten)
└── maschinenverleih/                   <- die Spring-Boot-Anwendung
    ├── pom.xml, mvnw
    ├── db/
    │   ├── schema.sql                  <- Grundschema (nicht ändern)
    │   ├── data.sql                    <- Beispieldaten (nicht ändern)
    │   └── migrationen/001…006_*.sql   <- nummerierte Migrationen; deine ist 007
    ├── docs/                           <- Konzepte: rollen-und-rechte.md, datenschutz.md, chatbot-konzept.md,
    │                                      ticketsystem-recherche.md (Hintergrund), diese Datei, die Spezifikation
    └── src/
        ├── main/java/de/projektarbeit/maschinenverleih/
        │   ├── config/        SecurityConfig (URL-Regeln), MailConfig, OpenApiConfig
        │   ├── model/         JPA-Entities und Enums (Rolle, Berechtigung, ReservierungsStatus, …)
        │   ├── repository/    Spring-Data-Repositories
        │   ├── dto/           Records XyzRequest (mit Bean Validation) und XyzResponse.von(entity)
        │   ├── service/       Fachlogik, @Transactional, Audit, @PreAuthorize; service/mail/ für E-Mails
        │   ├── security/      ZugriffsPruefung (IDOR), ZugriffVerweigertHandler (403 + Audit), AngemeldeterBenutzer
        │   ├── web/           Thymeleaf-Controller, Formular-Klassen, Formularpruefung, AktuellerBenutzerAdvice
        │   ├── controller/    REST-API (/api/**, nur Administrator) – für Tickets NICHT nötig
        │   └── chat/          Hilfe-Assistent: ChatService, ChatHandler-Implementierungen, AbsichtsErkennung
        ├── main/resources/
        │   ├── application.properties
        │   ├── templates/     fragments/layout.html, index.html, reservierungen/, assistent/, mail/, …
        │   └── static/        css/app.css, js/app.js, js/chat.js, img/icons.svg
        └── test/java/…        JUnit-5-Tests (Integrationstests gegen echte PostgreSQL)
```

### 3.3 Technik

- **Java 25**, **Spring Boot 4.1.1**, Spring Security 7, Spring Data JPA (Hibernate), Thymeleaf, Bean Validation,
  Spring Mail, springdoc-openapi, Apache POI, **PostgreSQL 16**, Maven Wrapper (`./mvnw`).
- `spring.jpa.hibernate.ddl-auto=none`: **Die Anwendung erzeugt keine Tabellen.** Das ist eine Vorgabe der Schule.
  Das Schema entsteht nur aus den SQL-Skripten. Neue Entities brauchen deshalb immer passende Tabellen in der
  Migration.
- `spring.jpa.open-in-view=false`: Lazy-Daten nur innerhalb von `@Transactional`-Service-Methoden laden. Controller
  und Templates bekommen fertige Records (DTOs), keine Entities mit offenen Lazy-Beziehungen.
- Datenbankschema `maschinenverleih` (`search_path`), Locale fest `de_DE`.

### 3.4 Namens- und Codekonventionen

- **Alles auf Deutsch:** Klassen, Methoden, Variablen, Tabellen, Kommentare (z. B. `ReservierungService.stornieren`,
  `kundeFuerListe`, `ablehnungsgrund`).
- **In Bezeichnern und Kommentaren ASCII-Umschrift** (`ae`, `oe`, `ue`, `ss`): `pruefe`, `geloest`, `Begruendung`.
  **In sichtbaren Texten** (Templates, Meldungen, Mails) echte Umlaute und typografische Anführungszeichen „…“.
- Enums mit Anzeigenamen: `ReservierungsStatus.BESTAETIGT("Bestätigt")` plus `getBezeichnung()`.
  Gespeichert wird der Konstantenname (`@Enumerated(EnumType.STRING)`).
- DTOs als Java-Records in `dto/`: `XyzRequest` mit Validierungsannotationen und deutschen Meldungen
  (`@NotBlank(message = "Betreff ist ein Pflichtfeld")`), `XyzResponse` mit `static von(Entity)`.
- Konstruktor-Injection, keine Feld-Injection (außer in Tests mit `@Autowired`).
- Fachliche Fehler als `ResponseStatusException` mit deutscher Meldung: `404` (nicht gefunden), `409` (Zustand passt
  nicht, z. B. „Nur offene Anfragen können bestätigt werden – …“), `400` (ungültige Eingabe).
- Kommentare erklären das **Warum**, oft mit Bezug zur Story („Ticket 2 zu US 8“). Achtung: In alten Kommentaren
  bedeutet „Ticket N“ eine Backlog-Aufgabe, nicht das neue Ticketsystem.

### 3.5 Rollen und Berechtigungen (wichtigstes Sicherheitskonzept)

Der Code prüft **nie die Rolle**, sondern immer eine **Berechtigung**. Rollen bündeln Berechtigungen an genau einer
Stelle: im Enum `model/Rolle.java`. Die Berechtigungen stehen in `model/Berechtigung.java`. Der Konstantenname ist
zugleich die Spring-Security-Authority.

| Rolle | Aufgabe | Berechtigungen heute |
|---|---|---|
| `ADMINISTRATOR` | IT bzw. Geschäftsleitung | **alle außer den Kundenrechten**: `EnumSet.complementOf(EnumSet.of(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN))` |
| `SACHBEARBEITUNG` | Tagesgeschäft | `STAMMDATEN_LESEN`, `STAMMDATEN_BEARBEITEN`, `HISTORIE_LESEN`, `RESERVIERUNGEN_ALLE_LESEN`, `RESERVIERUNGEN_ALLE_BEARBEITEN`, `RESERVIERUNGEN_FREIGEBEN`, `CHAT_PFLEGEN` |
| `BUCHHALTUNG` | nur lesen, Abrechnung | `STAMMDATEN_LESEN`, `RESERVIERUNGEN_ALLE_LESEN`, `ABRECHNUNG_EXPORTIEREN` |
| `KUNDE` | eigener Kunde | `RESERVIERUNGEN_EIGENE`, `EIGENE_KUNDENDATEN` |

**Falle:** Weil der Administrator per `complementOf` definiert ist, bekommt er **jede neue Berechtigung automatisch**,
also auch ein neues Kundenrecht. Das neue Recht `TICKETS_EIGENE` muss deshalb in die Ausschlussmenge.
`RolleTest` prüft „Administrator ohne Kundenrechte“ und „Mitarbeiter- und Kundenrechte schließen sich aus“.

Ein Benutzerkonto (`model/Benutzer`, Tabelle `benutzer`) hat `benutzername`, `rolle`, `aktiv` und bei Kunden genau
einen `kunde`. **Konten haben keine E-Mail-Spalte und werden nie gelöscht, nur deaktiviert.**

**Durchsetzung an drei Stellen** (alle drei sind Pflicht):

1. **URL-Regeln** in `config/SecurityConfig.java` (`authorizeHttpRequests`). Die **erste passende Regel gewinnt**,
   deshalb stehen die Regeln von speziell nach allgemein, z. B.:
   ```java
   .requestMatchers(HttpMethod.POST, "/reservierungen/*/bestaetigen", "/reservierungen/*/ablehnen")
   .hasAuthority(RESERVIERUNGEN_FREIGEBEN.name())
   .requestMatchers("/reservierungen/**")
   .hasAnyAuthority(RESERVIERUNGEN_ALLE_LESEN.name(), RESERVIERUNGEN_EIGENE.name())
   …
   .anyRequest().authenticated()
   ```
2. **`@PreAuthorize`** an Service-Methoden (`@EnableMethodSecurity` ist aktiv), z. B.
   `@PreAuthorize("hasAuthority('RESERVIERUNGEN_FREIGEBEN')")` an `ReservierungService.bestaetigen`.
3. **Prüfung je Datensatz (IDOR-Schutz)** in `security/ZugriffsPruefung.java`: Methoden wie
   `pruefeLesezugriff(zielKundeId, "reservierung", id)` lassen Mitarbeiter mit dem passenden `_ALLE_`-Recht durch,
   Kunden nur bei eigener `kundeId`. Sonst werfen sie `FremderDatensatzException(tabelle, id)` (eine
   `AccessDeniedException`). `kundeFuerListe(...)` und `kundeFuerBuchung(...)` erzwingen bei Kunden immer die eigene
   Kunden-ID. `eigeneKundeId()` liefert nie `null`.

**Jede Ablehnung** (URL-Regel, `@PreAuthorize`, `FremderDatensatzException`, CSRF) läuft durch
`security/ZugriffVerweigertHandler`: Antwort 403 und genau **ein** Audit-Eintrag `ZUGRIFF_VERWEIGERT` (eigene
Transaktion, übersteht Rollbacks). Fremde Datensätze ergeben bewusst **403 mit Audit** (nicht 404), nicht vorhandene
404.

In Templates steht `aktuellerBenutzer` zur Verfügung (`web/AktuellerBenutzerAdvice`): `mitarbeiter` (hat
`RESERVIERUNGEN_ALLE_LESEN`), `kunde` (hat `RESERVIERUNGEN_EIGENE`), `darf('BERECHTIGUNG')`, `darfReservieren()`.

### 3.6 Fachliches Datenmodell (Auszug)

- `maschine`: `inventarnummer` (eindeutig), `bezeichnung`, `kategorie_id`, `standort_id`, `tagesmietpreis`,
  `wartungsintervall_std`, `betriebsstunden`, **`status`**: `VERFUEGBAR`, `IN_WARTUNG`, `AUSSER_BETRIEB` (Enum
  `MaschinenStatus`). Nur `VERFUEGBAR` lässt sich reservieren bzw. bestätigen (sonst 409). Eine Maschine mit
  Reservierungen kann man nicht löschen (`MaschineService.loeschen` → 409, „stattdessen Außer Betrieb setzen“).
- `kunde`: `kundennummer` (z. B. K-0001), Name bzw. Firma, `email` (kann bei Altkunden fehlen!), Anschrift,
  `bemerkung` (**interne Notiz der Mitarbeiter, für Kunden nie sichtbar** – das Vorbild für interne Ticket-Notizen).
  Nützliche Getter: `getAnzeigename()`, `getBriefanrede()`, `getKundennummer()`, `getEmail()`.
- `reservierung`: `kunde_id`, `maschine_id`, `von`, `bis`, `status`, `tagesmietpreis` (Preis-Snapshot),
  `ablehnungsgrund`, `erstellt_am`. Lebenszyklus (`ReservierungsStatus`):
  `ANGEFRAGT → BESTAETIGT | ABGELEHNT (mit Pflicht-Begründung) | STORNIERT`, `BESTAETIGT → STORNIERT`.
  In der Oberfläche heißt die Nummer „Reservierungsnummer #12“.
- `benutzer`: siehe 3.5.
- `audit_log`: `benutzer`, `aktion`, `tabelle`, `datensatz_id`, `alt`, `neu`, Zeitpunkt.
- `chat_faq`, `chat_faq_zielgruppe`, `chat_synonym`, `chat_hinweis`: Inhalte des Hilfe-Assistenten.

**Nebenläufigkeit:** Änderungen laden den Datensatz mit Zeilensperre (`@Lock(PESSIMISTIC_WRITE)` in
`findeUndSperre(id)` im Repository) und prüfen dann den Zustand. Wer zu spät kommt, bekommt 409 mit deutscher
Meldung. Vorbild: `ReservierungService.ladeOffeneAnfrage`.

### 3.7 Datenbank und Migrationen

- Konventionen: deutsche Namen in ASCII, Tabellen im Singular, `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`,
  Fremdschlüssel `<ziel>_id`, Enums als `VARCHAR(20)` mit `CHECK (spalte IN ('KONSTANTE', …))`, benannte Constraints
  `fk_<tabelle>_<ziel>`, `ck_<tabelle>_<regel>`, `ix_<tabelle>_<zweck>`, Zeitstempel
  `erstellt_am TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP`.
- Pflichttexte mit `CHECK (btrim(text) <> '')`. Bedingte Pflicht z. B.
  `CHECK ((status = 'ABGELEHNT') = (ablehnungsgrund IS NOT NULL AND btrim(ablehnungsgrund) <> ''))`.
- Arbeitslisten mit Teilindex, z. B. `CREATE INDEX … ON reservierung (von) WHERE status = 'ANGEFRAGT'`.
- **Aufbau einer Migration** (Vorbild: `db/migrationen/006_hilfe_assistent.sql`, lies sie ganz): Kopfkommentar mit
  Zweck und „Ausführen: einmalig NACH 006…, als Schema-Besitzer (fynn) – BEVOR die neue Version auf den Server
  kommt“; Hinweis „Server: von Hand in DataGrip oder psql / CI: automatisch“; „darf gefahrlos mehrfach laufen und
  läuft in EINER Transaktion“. Dann `SET client_encoding TO 'UTF8'; SET search_path TO maschinenverleih; BEGIN; …
  COMMIT;` mit `CREATE TABLE IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`, und am Ende der `DO $$ … GRANT SELECT,
  INSERT, UPDATE, DELETE ON … TO maschinenverleih_app …$$;`-Block (nur auf dem Server vorhanden, in der CI
  übersprungen).
- Die CI spielt `schema.sql`, dann **alle** `db/migrationen/*.sql` der Nummer nach und zuletzt `data.sql` mit
  `psql -v ON_ERROR_STOP=1` ein. Deine 007 muss diese Kette fehlerfrei durchlaufen, **auch ein zweites Mal**
  (Idempotenz).

### 3.8 Oberfläche (Thymeleaf) und ihre Muster

Lies als Vorbilder **vollständig**: `templates/fragments/layout.html`, `templates/reservierungen/liste.html`,
`templates/reservierungen/detail.html`, `templates/assistent/frage.html`, `templates/index.html`,
`web/ReservierungSeitenController.java`, `web/AssistentPflegeController.java`, `web/Formularpruefung.java`,
`static/js/app.js`.

- **Layout:** Jede Seite bindet `th:replace="~{fragments/layout :: layout(~{::title}, ~{::#seite})}"` ein, der
  Inhalt steht in `<div id="seite">`. Der Seitentitel lautet „Seitenname – Maschinenverleih“, bei Formularfehlern mit
  dem Präfix „Fehler: “.
- **Navigation** in `layout.html`: Einträge je Berechtigung per `th:if`, der aktive Punkt über das Model-Attribut
  `seite` und `aria-current="page"`. Heute hat der Administrator 8 Einträge, die Sachbearbeitung 6, die Buchhaltung
  5 und der Kunde 4. Die 8 Einträge des Administrators passen ab 1241 px nur mit engeren Abständen gerade noch in
  eine Zeile (`navigation--kompakt`) – **kein neunter Mitarbeiter-Eintrag**.
- **Rückmeldungen nach POST:** Post/Redirect/Get mit Flash-Attributen `meldung` (Erfolg, `role="status"`) und
  `fehlermeldung` (`role="alert"`), gerendert im Layout. Ein Controller fängt `ResponseStatusException` und schreibt
  `e.getReason()` in `fehlermeldung`. Eingegebene Texte bei Fehlern als Flash zurückgeben (Vorbild: `grund` beim
  Ablehnen).
- **Formulare:** Formular-Klasse (`web/XyzFormular`, mutable, mit `alsRequest()`), `@ModelAttribute("formular")` +
  `BindingResult`, `pruefung.pruefe(request, ergebnis)` (Bean Validation in Feldreihenfolge), fachliche Fehler aus
  dem Service mit `pruefung.uebernehme(e, ergebnis, FELDER)` an das passende Feld. **Fehlerliste** oben im Formular
  (`<div … role="alert" tabindex="-1" id="fehlerliste" data-fehlerliste>` mit Sprunglinks `#feldname`; `app.js`
  fokussiert sie). Felder mit `<label for>`, Pflicht-Sternchen `aria-hidden="true"`, `aria-describedby` auf Hinweis
  und Fehler, `aria-invalid="true"` bei Fehlern, Klasse `feld--fehler`, `maxlength`, `novalidate` am Formular (die
  Prüfung macht der Server).
- **Rückfrage-Dialog:** Formulare mit `data-rueckfrage="Text"`, `data-rueckfrage-titel`, `data-rueckfrage-knopf`
  öffnen das globale `<dialog id="rueckfrage">` (`app.js`). Ohne JavaScript greift `confirm()`.
- **Tabellen:** `<div class="tabelle-rahmen" tabindex="0" role="region" aria-label="…">` + `<table class="tabelle">`
  mit `<caption>` („3 Reservierung(en)“) und `<th scope="col">`. Leerer Zustand als `<div class="leer">` mit
  Überschrift und Aufruf zum Handeln. Zeilenaktionen als `icon-btn` mit `sr-only`-Text, der den Eintrag nennt.
- **Status** immer als Text-Plakette: `<span class="plakette status-<konstante_klein>">Bezeichnung</span>`. Farben in
  `app.css` (`.status-bestaetigt` grün, `.status-angefragt` gelb, `.status-abgelehnt` rot, Kontrast geprüft ≥ 5,9 : 1).
  Für neue Status neue Klassen mit **den vorhandenen Farbvariablen** anlegen, keine neuen Farben erfinden.
- **Weitere Bausteine:** `.seitenkopf` mit `.ueberzeile` und `<h1>`, `.brotkrumen`, `.karte`, `.filterleiste`
  (GET-Formular), `.meldung meldung--info|--erfolg|--fehler`, `dl.details`, `.btn btn-primaer|btn-zweit`,
  `.feldgruppe` (fieldset/legend), `.formular-raster`, `.feld`, `.feld-hinweis`, `.feld-fehler`. Icons über
  `<svg aria-hidden="true" focusable="false"><use href="/img/icons.svg#name"/></svg>`.
- **Texte von Benutzern immer mit `th:text`** ausgeben, **nie `th:utext`** (XSS). Zeilenumbrüche per CSS
  (`white-space: pre-line`), nicht per HTML.
- **Hell-/Dunkelmodus:** über `:root[data-theme="hell"]` bzw. `prefers-color-scheme`. Beides muss funktionieren.
- `app.js` scrollt per Tastatur fokussierte Elemente in Tabellenrahmen sichtbar.

### 3.9 Audit, E-Mail und Ereignisse

- **Audit:** `AuditService.protokolliere(AuditAktion aktion, String tabelle, Long datensatzId, Object alt, Object neu)`
  speichert `alt.toString()`/`neu.toString()` in derselben Transaktion. Aktionen (DB-CHECK `ck_audit_log_aktion`):
  `ANGELEGT, GEAENDERT, GELOESCHT, IMPORTIERT, EXPORTIERT, ANMELDUNG_FEHLGESCHLAGEN, KONTO_GESPERRT,
  PASSWORT_GEAENDERT, ZUGRIFF_VERWEIGERT`. **Für Tickets keine neue Aktion** anlegen, `ANGELEGT`/`GEAENDERT` reichen.
  Statuswechsel werden heute als `GEAENDERT` mit altem und neuem Stand protokolliert.
- **E-Mail:** Der Service veröffentlicht ein unveränderliches Event-Record (`service/mail/ReservierungsMailEvent`),
  **befüllt innerhalb der Transaktion** (wegen LAZY). `ReservierungsMailListener` verschickt es mit
  `@Async @TransactionalEventListener(phase = AFTER_COMMIT)`: kein Commit, keine Mail. `MailService` wirft nie nach
  außen, sendet Text- und HTML-Teil (Thymeleaf-Vorlagen unter `templates/mail/`), maskiert E-Mails im Log und
  prüft `istVersandBereit()`. `empfaengerEmail == null` bedeutet: nichts senden. Lies `MailService` vollständig und
  übernimm den Aufbau. Mails enthalten heute **keine Links** (es gibt keine Basis-URL-Einstellung).
- **Keine geplanten Jobs:** Im Projekt gibt es kein `@Scheduled`/`@EnableScheduling`. Für das MVP auch keine
  einführen. Fristen werden bei der Anzeige berechnet.

### 3.10 Hilfe-Assistent (nur relevant für Teil F der Spezifikation)

Lies `docs/chatbot-konzept.md`. Kurz:
- `POST /chat/nachricht` (JSON) → `ChatService`: Absicht erkennen (`AbsichtsErkennung`, gewichtete Stichwörter,
  `MINDESTPUNKTE = 2`), Rechte prüfen, passenden `ChatHandler` aufrufen.
- Jede `ChatAktion` braucht **genau einen** Handler, sonst startet die Anwendung nicht. Der Handler-Vertrag umfasst
  `aktion()`, `bezeichnung()`, `berechtigungen()` (leer = jeder Angemeldete), `erlaubtFuer(...)`, `keineAuskunft()`
  und `beantworte(ChatKontext)`.
- Antworten bestehen aus `Baustein`en (`Text`, `Liste`, `Hinweis`, `Karten`, `Links` mit `Verweis(text, url, …)`,
  `Zeitraum`, `Tabelle`). Verweise sind nur relative App-Adressen.
- **Der Assistent ändert nichts und speichert nichts.** Daran ändert das Ticketsystem nichts: Er verlinkt nur auf
  das vorausgefüllte Formular. Vorbild: der Link „Diese Maschine reservieren“ im `MaschinenSucheHandler`.
- Doppelbelegungen: „Anfrage“, „#12“, „Nr. 12“ und „Anfrage 12“ bedeuten Reservierungen. Das
  Inventarnummernmuster `\b([a-z]{1,4})\s?-?\s?(\d{2,8})\b` würde „T-12“ treffen. `AbsichtsErkennungTest` rechnet
  mit festem „heute“ (`LocalDate.of(2026, 12, 17)`).

### 3.11 Bauen und testen

**Wegwerf-Datenbank** (nur lokal, die Zugangsdaten `test`/`test` sind Wegwerfwerte wie in der CI):

```bash
docker run --rm -d --name mv-test-pg -e POSTGRES_USER=test -e POSTGRES_PASSWORD=test -e POSTGRES_DB=postgres -p 55432:5432 postgres:16
```

Ohne Docker: eine lokale PostgreSQL-16-Instanz auf einem freien Port (z. B. 55432) mit Benutzer `test`. Dann im
Ordner `maschinenverleih/` die Skripte wie die CI einspielen:

```bash
export PGPASSWORD=test
psql -h localhost -p 55432 -U test -d postgres -v ON_ERROR_STOP=1 -f db/schema.sql
for skript in db/migrationen/*.sql; do psql -h localhost -p 55432 -U test -d postgres -v ON_ERROR_STOP=1 -f "$skript"; done
psql -h localhost -p 55432 -U test -d postgres -v ON_ERROR_STOP=1 -f db/data.sql
```

Für den Idempotenz-Test spielst du danach `db/migrationen/007_ticketsystem.sql` noch einmal ein. Das muss fehlerfrei
durchlaufen. Wenn sich 007 während der Entwicklung ändert, setzt du die Wegwerf-DB neu auf (Container löschen und
neu starten).

**Alle Tests** (immer mit `clean`, immer mit allen Variablen):

```bash
DB_HOST=localhost DB_PORT=55432 DB_NAME=postgres DB_USER=test DB_PASSWORD=test MAIL_ENABLED=false ./mvnw -B clean verify
```

Einzelne Testklasse: `… ./mvnw -B clean verify -Dtest=TicketIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`.
Ein Fehler des `MailService` im Log ist erwartet (kein Mailserver), solange die Tests grün sind.

**Anwendung lokal starten** (für die Sichtprüfung und die Barrierefreiheit), nur gegen die Wegwerf-DB:

```bash
DB_HOST=localhost DB_PORT=55432 DB_NAME=postgres DB_USER=test DB_PASSWORD=test MAIL_ENABLED=false \
ADMIN_USER=admin-lokal ADMIN_PASSWORD=<selbst gewähltes Wegwerf-Passwort, 12-72 Zeichen> ./mvnw spring-boot:run
```

Beim ersten Start wird so ein Administratorkonto in der **Wegwerf-DB** angelegt. Weitere Testkonten (Sachbearbeitung,
Buchhaltung, Kunde) legst du über `/benutzer` an. Verwende nur ausgedachte Wegwerf-Passwörter, nie echte. Die
Anwendung läuft auf `http://localhost:8080`.

**Testkonventionen** (Vorbild: `src/test/…/security/FreigabeIntegrationTest.java`, `RechteMatrixIntegrationTest.java`,
`model/RolleTest.java`):
- `@SpringBootTest @AutoConfigureMockMvc @Transactional @RecordApplicationEvents`: echte Security-Filterkette, echte
  DB, jeder Test wird zurückgerollt. Mails werden dadurch nie verschickt (AFTER_COMMIT kommt nie). Geprüft werden
  die Events (`ApplicationEvents`).
- Testdaten je Lauf mit Kennung aus `UUID`, Konten mit Präfix (z. B. `test-ticket-`) je Rolle,
  `new BCryptPasswordEncoder(4)` für schnelle Hashes. Anmelden mit `.with(user(AngemeldeterBenutzer.von(konto)))`,
  POST immer mit `.with(csrf())`. Für direkte Service-Aufrufe mit `@PreAuthorize` den `SecurityContextHolder` setzen
  (Methode `angemeldetAls` im Vorbild).
- `@AfterTransaction`: Audit-Zeilen der Testkonten per `JdbcTemplate` löschen (`ZUGRIFF_VERWEIGERT` überlebt den
  Rollback, weil er in eigener Transaktion geschrieben wird).
- Die Rechte-Matrix ist eine `@CsvSource`-Tabelle „Adresse | Admin | Sachb. | Buchh. | Kunde“ mit erwarteten
  HTTP-Status. Zu jeder 403 wird genau ein Audit-Eintrag erwartet.

### 3.12 Barrierefreiheit (Pflicht, wird nachgeprüft)

Das Projekt erfüllt **WCAG 2.2 AA**. Fynn prüft nach dir selbst mit **axe-core** und **Lighthouse**. Für neue und
geänderte Seiten gilt:
- **axe-core** mit den Tags `wcag2a, wcag2aa, wcag21a, wcag21aa, wcag22aa` (dazu `best-practice`) meldet
  **0 Verstöße**.
- **Lighthouse:** Barrierefreiheit **100** und Best Practices **100**.
- Geprüft wird im hellen und im dunklen Modus, bei 1280 px und 320 px Breite, bei 200 % und 400 % Zoom (Umbruch ohne
  waagrechtes Scrollen außer in Tabellenrahmen), nur mit der Tastatur (sichtbarer Fokus, sinnvolle Reihenfolge,
  Dialog bedienbar) und mit erzwungenen Farben (forced-colors).
- Prüfwerkzeuge darfst du lokal benutzen (z. B. `npx @axe-core/cli`, `npx lighthouse`). Sie werden nicht ins
  Projekt eingebaut und nicht in die `pom.xml` aufgenommen.

### 3.13 Datenschutz

Lies `docs/datenschutz.md`. Wichtig: Es gibt ein **Verzeichnis der Verarbeitungstätigkeiten** mit Löschregeln.
Funktionen erscheinen in der Datenschutzerklärung (`templates/datenschutz.html`) erst, wenn sie live sind, über
Schalter `app.datenschutz.*` (Vorbild: `app.datenschutz.google-anmeldung` → `DatenschutzController` →
`th:if="${googleAnmeldung}"`). Die App speichert keine IP-Adressen, E-Mails stehen im Log nur maskiert, interne
Bemerkungen sieht der Kunde nie.

### 3.14 Dokumentation

Konzepte stehen in `docs/` im Stil von `docs/chatbot-konzept.md`: Entscheidungstabelle, Ablauf, Datenmodell,
Oberfläche und Barrierefreiheit, Datenschutz, Stufen, Tests. Rechte stehen als Matrix in
`docs/rollen-und-rechte.md`. Was du dort ändern musst, steht in der Spezifikation (Abschnitt 18).

---

## 4. Vorgehen (in dieser Reihenfolge)

**Phase 0 – Einlesen (noch nichts ändern).** Lies `docs/ticketsystem-anforderungen.md` vollständig und danach
mindestens diese Dateien:

- `model/Rolle.java`, `model/Berechtigung.java`, `config/SecurityConfig.java`, `security/ZugriffsPruefung.java`,
  `security/ZugriffVerweigertHandler.java`
- `model/Reservierung.java`, `repository/ReservierungRepository.java`, `service/ReservierungService.java`,
  `service/MaschineService.java`, `service/AuditService.java`
- `service/mail/*`, `templates/mail/*`
- `web/ReservierungSeitenController.java`, `web/AssistentPflegeController.java`, `web/Formularpruefung.java`,
  `web/StartseiteController.java`, `web/DatenschutzController.java`, `web/AktuellerBenutzerAdvice.java`
- `templates/fragments/layout.html`, `templates/reservierungen/liste.html` und `detail.html`,
  `templates/assistent/frage.html`, `templates/index.html`, `templates/datenschutz.html`
- `static/js/app.js`, den Plaketten- und Statusteil von `static/css/app.css`
- `db/migrationen/005_reservierung_freigabe.sql`, `db/migrationen/006_hilfe_assistent.sql`
- `src/test/…/security/FreigabeIntegrationTest.java`, `RechteMatrixIntegrationTest.java`, `model/RolleTest.java`
- `docs/rollen-und-rechte.md`, `docs/datenschutz.md`, `docs/chatbot-konzept.md`

Zum Hintergrund (optional): `docs/ticketsystem-recherche.md`.

**Phase 1 – Plan vorlegen und auf Freigabe warten.** Schreibe einen kurzen Umsetzungsplan: Dateien neu bzw.
geändert, Reihenfolge, deine offenen Fragen und alle Stellen, an denen Spezifikation und Code nicht zusammenpassen.
**Warte auf Fynns OK, bevor du Code schreibst.**

**Phase 2 – Umsetzen in Teilen.** Halte die Reihenfolge der Spezifikation ein (Teil A bis G). Nach jedem Teil:
kompilieren und die betroffenen Tests ausführen. Nach Teil C und nach Teil G die **gesamte** Testsuite.
Teil F (Hilfe-Assistent) erst, wenn A–E komplett und grün sind.

**Phase 3 – Prüfen.**
1. Wegwerf-DB neu aufsetzen, die Skriptkette wie in der CI einspielen, 007 ein zweites Mal einspielen.
2. `./mvnw -B clean verify` (mit allen Variablen): 0 Fehler.
3. Die Anwendung lokal starten und jede neue Seite mit jeder Rolle durchklicken (Kunde, Sachbearbeitung,
   Administrator, Buchhaltung).
4. Barrierefreiheit nach 3.12 auf allen Seiten aus Abschnitt 16 der Spezifikation.
5. Regression: Kopfzeile des Administrators zwischen 1241 und 1280 px ohne waagrechtes Scrollen, Startseite,
   Reservierungsliste und -detail, Chatfenster.
6. Die Wegwerf-DB und die gestartete Anwendung am Ende beenden.

**Phase 4 – Bericht an Fynn** (auf Deutsch, knapp):
- Was umgesetzt ist, Teil für Teil, mit Abweichungen von der Spezifikation und deren Begründung.
- Testergebnis (Anzahl Tests, Fehler) und Ergebnis der Barrierefreiheitsprüfung je Seite (axe-Verstöße,
  Lighthouse-Werte).
- Liste aller neuen und geänderten Dateien.
- Hinweis für den Server: „`007_ticketsystem.sql` muss VOR dem Deploy als Schema-Besitzer eingespielt werden.“
- Vorschlag für eine Commit-Nachricht (nur als Text, **nicht** ausführen).
- Offene Punkte und Ideen für Stufe 2.

---

## 5. Definition of Done

- [ ] Alle **Muss**-Anforderungen der Spezifikation umgesetzt, die Abnahmekriterien (Spezifikation Abschnitt 19)
      erfüllt
- [ ] `007_ticketsystem.sql` läuft in der CI-Kette und ein zweites Mal fehlerfrei
- [ ] `./mvnw -B clean verify` grün: alle bisherigen und alle neuen Tests
- [ ] Neue Rechte an allen drei Stellen erzwungen (URL-Regel, `@PreAuthorize`, Prüfung je Datensatz) und in der
      Rechte-Matrix getestet
- [ ] Interne Notizen in keiner Kundenansicht und keiner Kundenmail. Beides ist getestet
- [ ] axe-core 0 Verstöße, Lighthouse Barrierefreiheit 100 und Best Practices 100 auf allen neuen bzw. geänderten
      Seiten, hell und dunkel
- [ ] Doku aktualisiert (`docs/ticketsystem.md` neu, `rollen-und-rechte.md`, `datenschutz.md`, US 17 in
      `user_stories.md`)
- [ ] Keine Git-Befehle ausgeführt, keine `.env`- und keine `Altdaten`-Dateien geöffnet, nichts auf dem Server
      verändert
