-- Migration 006: Hilfe-Assistent (US 16, Stufe 4) - pflegbare Inhalte in der Datenbank
--
-- 1. chat_faq + chat_faq_zielgruppe: haeufige Fragen mit Antwort, Schritten, Links und Stichwoertern fuer die
--    Freitext-Erkennung. Welche Rollen eine Frage sehen, steht in chat_faq_zielgruppe (eine Zeile je Rolle).
--    Bisher standen die Fragen fest im Code (FaqKatalog) - sie werden hier einmalig uebernommen.
-- 2. chat_synonym: eigene Begriffe der Kunden, z. B. "Hebebuehne" bedeutet die Kategorie "Arbeitsbuehne".
--    Ein Synonym zeigt auf GENAU EINES: eine Kategorie, einen Standort oder ein anderes Wort.
-- 3. chat_hinweis: zeitlich begrenzte Hinweise, die beim Oeffnen des Chats erscheinen (z. B. Inventur).
-- 4. maschine.erstellt_am: Anlagedatum fuer "Welche Maschinen sind neu?". Bestehende Maschinen bekommen
--    bewusst KEIN Datum (NULL = unbekannt) - sonst waeren am Tag der Migration alle Maschinen "neu".
-- 5. Rechte fuer den Datenbank-Benutzer der Anwendung auf dem Server (wie in 003).
--
-- Gepflegt wird ueber die Seite /assistent (Berechtigung CHAT_PFLEGEN: Administrator und Sachbearbeitung),
-- jede Aenderung steht im Audit-Log. Chatverlaeufe werden weiterhin NICHT gespeichert.
--
-- Ausfuehren: einmalig NACH 005_reservierung_freigabe.sql, als Schema-Besitzer (fynn) - und zwar BEVOR die
-- neue Version auf den Server kommt (ohne die Tabellen kann der Hilfe-Assistent keine Antwort geben).
--   Server: von Hand in DataGrip oder psql
--   CI:     automatisch in .github/workflows/test.yml (alle Dateien in db/migrationen/ der Nummer nach)
-- Das Skript darf gefahrlos mehrfach laufen und laeuft in EINER Transaktion. Die Fragen werden nur
-- eingefuegt, solange es noch keine gibt - gepflegte Inhalte bleiben bei einem erneuten Lauf unveraendert.

-- Die Texte enthalten Umlaute und typografische Anfuehrungszeichen: Die Datei ist UTF-8 - das muss auch
-- psql wissen, egal welche Spracheinstellung der Rechner hat.
SET client_encoding TO 'UTF8';
SET search_path TO maschinenverleih;

BEGIN;

-- 1. Haeufige Fragen ------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_faq (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    frage           VARCHAR(150)  NOT NULL,
    -- Absaetze durch eine Leerzeile getrennt; nur reiner Text (der Browser setzt ihn nie als HTML ein)
    antwort         VARCHAR(2000) NOT NULL,
    -- optional: Schritt-fuer-Schritt-Anleitung, ein Schritt je Zeile
    schritte        VARCHAR(2000),
    -- optional: Links auf Seiten der Anwendung, je Zeile "Text | /adresse"
    links           VARCHAR(1000),
    -- Kurzschreibweise, z. B. "storn*:3 absagen =frei" (siehe Klasse Stichwort)
    stichwoerter    VARCHAR(500)  NOT NULL,
    reihenfolge     INTEGER       NOT NULL DEFAULT 100,
    auf_start       BOOLEAN       NOT NULL DEFAULT FALSE,
    suche_anbieten  BOOLEAN       NOT NULL DEFAULT FALSE,
    aktiv           BOOLEAN       NOT NULL DEFAULT TRUE,
    erstellt_am     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    geaendert_am    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_chat_faq_frage UNIQUE (frage),
    CONSTRAINT ck_chat_faq_frage CHECK (btrim(frage) <> ''),
    CONSTRAINT ck_chat_faq_antwort CHECK (btrim(antwort) <> ''),
    CONSTRAINT ck_chat_faq_stichwoerter CHECK (btrim(stichwoerter) <> ''),
    CONSTRAINT ck_chat_faq_reihenfolge CHECK (reihenfolge BETWEEN 0 AND 9999)
);

CREATE TABLE IF NOT EXISTS chat_faq_zielgruppe (
    faq_id  BIGINT      NOT NULL,
    rolle   VARCHAR(20) NOT NULL,
    CONSTRAINT pk_chat_faq_zielgruppe PRIMARY KEY (faq_id, rolle),
    CONSTRAINT fk_chat_faq_zielgruppe_faq FOREIGN KEY (faq_id) REFERENCES chat_faq (id) ON DELETE CASCADE,
    CONSTRAINT ck_chat_faq_zielgruppe_rolle
        CHECK (rolle IN ('ADMINISTRATOR', 'SACHBEARBEITUNG', 'BUCHHALTUNG', 'KUNDE'))
);

-- 2. Synonyme --------------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_synonym (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- vereinheitlicht gespeichert: Kleinbuchstaben, ae statt ä, ein Wort (siehe Klasse TextNormalisierer)
    begriff         VARCHAR(50) NOT NULL,
    kategorie_id    BIGINT,
    standort_id     BIGINT,
    ersatz          VARCHAR(50),
    erstellt_am     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_chat_synonym_begriff UNIQUE (begriff),
    CONSTRAINT ck_chat_synonym_begriff CHECK (begriff ~ '^[a-z0-9]+$'),
    CONSTRAINT ck_chat_synonym_ersatz CHECK (ersatz IS NULL OR ersatz ~ '^[a-z0-9]+$'),
    -- genau ein Ziel: Kategorie ODER Standort ODER Ersatzwort
    CONSTRAINT ck_chat_synonym_ziel CHECK (num_nonnulls(kategorie_id, standort_id, ersatz) = 1),
    -- wird eine Kategorie bzw. ein Standort geloescht, sind ihre Synonyme ueberfluessig
    CONSTRAINT fk_chat_synonym_kategorie FOREIGN KEY (kategorie_id) REFERENCES kategorie (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_synonym_standort FOREIGN KEY (standort_id) REFERENCES standort (id) ON DELETE CASCADE
);

-- 3. Hinweise --------------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_hinweis (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    text            VARCHAR(300) NOT NULL,
    gueltig_von     DATE         NOT NULL,
    gueltig_bis     DATE         NOT NULL,
    erstellt_am     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    geaendert_am    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_chat_hinweis_text CHECK (btrim(text) <> ''),
    CONSTRAINT ck_chat_hinweis_zeitraum CHECK (gueltig_bis >= gueltig_von)
);

-- Der Chat fragt bei jedem Oeffnen "welche Hinweise gelten heute?"
CREATE INDEX IF NOT EXISTS ix_chat_hinweis_gueltig ON chat_hinweis (gueltig_bis, gueltig_von);

-- 4. Anlagedatum der Maschinen -----------------------------------------------------------------------------
ALTER TABLE maschine ADD COLUMN IF NOT EXISTS erstellt_am TIMESTAMP;
ALTER TABLE maschine ALTER COLUMN erstellt_am SET DEFAULT CURRENT_TIMESTAMP;

-- 5. Rechte fuer den Datenbank-Benutzer der Anwendung (nur auf dem Server, in der CI gibt es ihn nicht) -----
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'maschinenverleih_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON chat_faq, chat_faq_zielgruppe, chat_synonym, chat_hinweis
            TO maschinenverleih_app;
    END IF;
END
$$;

-- 6. Bisherige Fragen uebernehmen (nur, solange die Tabelle leer ist) ------------------------------------
-- Platzhalter wie {anzahl_maschinen} setzt der Assistent bei jeder Antwort frisch aus der Datenbank ein.
WITH neu AS (
    INSERT INTO chat_faq (frage, antwort, schritte, links, stichwoerter, reihenfolge, auf_start, suche_anbieten)
    SELECT v.frage, v.antwort, v.schritte, v.links, v.stichwoerter, v.reihenfolge, v.auf_start, v.suche_anbieten
    FROM (VALUES
        ('Wie bearbeite ich offene Anfragen?',
         'Kunden reservieren nicht sofort verbindlich, sondern stellen eine Anfrage. Die Maschine ist im Zeitraum dann schon für sie vorgemerkt.',
         E'Öffnen Sie die Reservierungen mit dem Status „Angefragt“.\nWählen Sie eine Anfrage aus.\nKlicken Sie auf „Bestätigen“ – oder schreiben Sie eine Begründung für den Kunden und klicken Sie auf „Anfrage ablehnen“.',
         'Offene Anfragen anzeigen | /reservierungen?status=ANGEFRAGT',
         'anfrage*:1 angefragt:2 offen*:1 freigeb*:2 freigabe*:2 bestaetig*:2 ablehn*:2 lehn*:1 bearbeit*:2 entscheid*:1',
         10, TRUE, FALSE),
        ('Wie reserviere ich für einen Kunden?',
         E'Suchen Sie unter „Suchen & Reservieren“ eine freie Maschine, klicken Sie auf „Diese Maschine reservieren“ und wählen Sie im Formular den Kunden aus.\n\nMit „Verbindlich reservieren“ ist die Reservierung sofort bestätigt – anders als Anfragen, die Kunden selbst stellen.',
         NULL,
         'Suchen & Reservieren | /suche',
         'reservier*:2 buch*:1 kunde*:1 telefon*:1 anruf*:1 verbindlich*:1',
         20, TRUE, TRUE),
        ('Wo finde ich die Abrechnung und den Excel-Export?',
         E'Unter „Abrechnung“ wählen Sie einen Zeitraum von höchstens 366 Tagen und sehen die Umsätze nach Leistungszeitraum: Eine Reservierung über das Monatsende zählt in jedem Monat nur mit ihren Tagen darin. Die Beträge sind netto, stornierte Reservierungen werden nicht berechnet.\n\nMit „Als Excel herunterladen“ speichern Sie das Ergebnis als Datei. Kurze Auswertungen, zum Beispiel „Buchungen 2026 pro Monat“, erstelle ich Ihnen auch direkt hier im Chat.',
         NULL,
         'Abrechnung öffnen | /abrechnung',
         'abrechnung*:3 abrechnen:3 export*:2 excel:2 rechnung*:2 netto:1 brutto:1 finde*:1',
         30, TRUE, FALSE),
        ('Wie lege ich ein Benutzerkonto an?',
         E'Unter „Benutzer“ legen Sie ein Konto mit Startpasswort an und wählen die Rolle – bei der Rolle Kunde auch den zugehörigen Kunden.\n\nNicht mehr benötigte Konten deaktivieren Sie, statt sie zu löschen. So bleibt nachvollziehbar, wer was geändert hat.',
         NULL,
         E'Benutzer anlegen | /benutzer/neu\nAlle Benutzer | /benutzer',
         'benutzer*:2 konto:1 konten:1 zugang*:2 zugaenge:2 rolle*:2 berechtigung*:2 rechte:1 mitarbeiter*:1 deaktivier*:2 sperr*:1 freischalt*:1',
         40, TRUE, FALSE),
        ('Wie lege ich Maschinen an oder importiere sie?',
         E'Unter „Maschinen“ legen Sie mit „Maschine anlegen“ einzelne Maschinen an. Viele Maschinen auf einmal übernehmen Sie mit „Excel importieren“ – am besten mit der Excel-Vorlage.\n\nBearbeiten und löschen können Sie Maschinen über die Symbole in der Liste. Jede Änderung steht in der Historie der Maschine.',
         NULL,
         E'Maschine anlegen | /maschinen/neu\nExcel importieren | /maschinen/import\nExcel-Vorlage herunterladen | /vorlagen/Maschinen_Import_Vorlage.xlsx',
         'maschine*:1 anleg*:2 leg*:1 import*:2 vorlage*:2 excel:1 inventar*:1 hinzufueg*:2 erfass*:2 pfleg*:1',
         50, TRUE, FALSE),
        ('Wie lege ich Kunden an oder importiere sie?',
         E'Unter „Kunden“ legen Sie mit „Kunde anlegen“ einzelne Kunden an. Kunden aus dem alten System übernehmen Sie mit „Altdaten importieren“.\n\nAnmelden kann sich ein Kunde erst, wenn ein Administrator ein Benutzerkonto mit der Rolle Kunde für ihn angelegt hat.',
         NULL,
         E'Kunde anlegen | /kunden/neu\nAltdaten importieren | /kunden/import',
         'kunde*:2 kundin*:2 anleg*:2 leg*:1 import*:1 altdaten:2 erfass*:1',
         60, FALSE, FALSE),
        ('Wie läuft eine Reservierung ab?',
         'So reservieren Sie eine Maschine:',
         E'Suchen Sie unter „Suchen & Reservieren“ eine freie Maschine für Ihren Zeitraum.\nKlicken Sie auf „Diese Maschine reservieren“ und dann auf „Reservierung anfragen“. Die Maschine ist im Zeitraum damit für Sie vorgemerkt.\nIhre Anfrage hat zunächst den Status „Angefragt“. Unsere Sachbearbeitung bestätigt sie oder lehnt sie mit Begründung ab.\nErst nach der Bestätigung ist die Reservierung verbindlich.',
         'Meine Reservierungen | /reservierungen',
         'ablauf*:2 laeuft:2 funktionier*:2 reservier*:2 buch*:1 anfrag*:1 verbindlich*:2',
         70, TRUE, TRUE),
        ('Wie storniere ich eine Reservierung?',
         E'Öffnen Sie die Reservierung unter „Meine Reservierungen“. Eine offene Anfrage nehmen Sie mit „Anfrage zurückziehen“ zurück, eine bestätigte Reservierung beenden Sie mit „Stornieren“. Stornierte Reservierungen werden nicht berechnet.\n\nAbgelehnte und bereits stornierte Reservierungen lassen sich nicht mehr ändern.',
         NULL,
         'Meine Reservierungen | /reservierungen',
         'storn*:3 zurueckzieh*:3 zurueckgezogen:3 zurueck*:1 absagen:2 absag*:1 abbestell*:2 abbrech*:2 kuendig*:2 loesch*:1 rueckgaengig:2 widerruf*:2',
         80, TRUE, FALSE),
        ('Wie wird der Mietpreis berechnet?',
         E'Mietpreis = Tagesmietpreis × Miettage. Der erste und der letzte Tag zählen mit: Von Montag bis Mittwoch sind es also 3 Miettage.\n\nAlle Preise verstehen sich zuzüglich Mehrwertsteuer. Abgerechnet wird nach tatsächlicher Mietdauer. Den Preis für eine bestimmte Maschine nenne ich Ihnen auch direkt, zum Beispiel „Was kostet der Minibagger für 3 Tage?“.',
         NULL,
         NULL,
         'preis*:2 mietpreis*:3 kost*:2 teuer*:2 guenstig*:2 gebuehr*:2 tarif*:2 mwst:2 mehrwertsteuer:2 netto:1 brutto:1 miettag*:2 berechn*:2 bezahl*:1 zahl*:1 euro:1',
         90, TRUE, TRUE),
        ('Meine Anfrage wurde abgelehnt – was nun?',
         E'Die Begründung unserer Sachbearbeitung steht in der Reservierung unter „Meine Reservierungen“.\n\nSie können jederzeit eine neue Anfrage stellen, zum Beispiel für einen anderen Zeitraum oder eine andere Maschine. Fragen zur Entscheidung beantwortet Ihnen unsere Sachbearbeitung.',
         NULL,
         E'Meine Reservierungen | /reservierungen\nKontakt (Impressum) | /impressum',
         'abgelehnt:4 ablehn*:2 abgewiesen:3 absage:2 warum:2 begruendung*:2 grund:1 =nun:2 tun:1 jetzt:1',
         100, FALSE, TRUE),
        ('Wie ändere ich meine Anschrift oder Kontaktdaten?',
         'Ihre gespeicherten Daten sehen Sie unter „Meine Daten“. Änderungen an Anschrift oder Kontaktdaten nimmt unsere Sachbearbeitung vor – bitte sprechen Sie uns an.',
         NULL,
         E'Meine Daten | /meine-daten\nKontakt (Impressum) | /impressum',
         'anschrift*:2 adresse*:2 kontaktdaten:3 telefonnummer*:2 handynummer*:2 umzug:2 umgezogen:2 daten:1 aender*:1 firma*:1 name*:1 mail*:1',
         110, FALSE, FALSE),
        ('Wie ändere ich mein Passwort?',
         E'Klicken Sie oben auf „Passwort ändern“ (Schlüssel-Symbol). Das neue Passwort muss mindestens 12 Zeichen lang sein – ein langer Satz ist leichter zu merken und sicherer als ein kurzes, kompliziertes Wort.\n\nPasswort vergessen? Dann kann ein Administrator Ihnen ein neues Passwort setzen.',
         NULL,
         'Passwort ändern | /konto/passwort',
         'passwort*:3 passwoerter:3 kennwort*:3 pw:2 anmeld*:1 login:1 einlogg*:1 vergessen:1 zugangsdaten:2',
         120, FALSE, FALSE),
        ('Was passiert mit meinen Daten im Chat?',
         E'Der Hilfe-Assistent arbeitet nach festen Regeln – ohne künstliche Intelligenz und ohne fremde Dienste. Ihre Nachrichten werden nur für die Antwort auf unserem Server verarbeitet und nicht gespeichert. Beim Seitenwechsel ist der Verlauf gelöscht.\n\nAlles Weitere steht in der Datenschutzerklärung.',
         NULL,
         'Datenschutzerklärung | /datenschutz',
         'datenschutz*:3 dsgvo:3 daten:1 gespeichert:2 speicher*:1 cookie*:2 privatsphaere:2 ki:1 kuenstlich*:1 chatverlauf:2 verlauf:1',
         130, FALSE, FALSE),
        ('Wie erreiche ich den Maschinenverleih?',
         'Unsere Kontaktdaten stehen im Impressum. Bei Fragen zu einer bestimmten Reservierung nennen Sie bitte ihre Nummer (z. B. #12).',
         NULL,
         'Impressum mit Kontaktdaten | /impressum',
         'kontakt*:2 impressum:3 erreich*:2 anruf*:2 telefon*:2 ansprechpartner*:2 mensch*:2 sachbearbeit*:2 support:2 email:1 mail*:1',
         140, FALSE, FALSE),
        ('Welche Maschinen und Standorte gibt es?',
         E'Zurzeit haben wir {anzahl_maschinen} Maschinen in {anzahl_kategorien} Kategorien: {kategorien}.\n\nUnsere Standorte: {standorte}.',
         NULL,
         NULL,
         'angebot*:3 sortiment*:3 maschinenpark:3 bestand:2 kategorien:2 standorte:2 welche:1 gibt:1 habt:1 haben:1 vermiet*:1 auswahl:1',
         150, FALSE, TRUE),
        ('Welche Maschinen sind neu?',
         'In den letzten 30 Tagen neu dazugekommen: {neue_maschinen}.',
         NULL,
         NULL,
         '=neu:2 =neue:2 =neuen:2 =neuer:2 neuheit*:3 neuzug*:3 dazugekommen:3 maschine*:1 welche:1',
         160, FALSE, TRUE)
    ) AS v(frage, antwort, schritte, links, stichwoerter, reihenfolge, auf_start, suche_anbieten)
    WHERE NOT EXISTS (SELECT 1 FROM chat_faq)
    RETURNING id, frage
)
INSERT INTO chat_faq_zielgruppe (faq_id, rolle)
SELECT neu.id, z.rolle
FROM neu
JOIN (VALUES
    ('Wie bearbeite ich offene Anfragen?', 'ADMINISTRATOR'),
    ('Wie bearbeite ich offene Anfragen?', 'SACHBEARBEITUNG'),
    ('Wie reserviere ich für einen Kunden?', 'ADMINISTRATOR'),
    ('Wie reserviere ich für einen Kunden?', 'SACHBEARBEITUNG'),
    ('Wo finde ich die Abrechnung und den Excel-Export?', 'ADMINISTRATOR'),
    ('Wo finde ich die Abrechnung und den Excel-Export?', 'BUCHHALTUNG'),
    ('Wie lege ich ein Benutzerkonto an?', 'ADMINISTRATOR'),
    ('Wie lege ich Maschinen an oder importiere sie?', 'ADMINISTRATOR'),
    ('Wie lege ich Maschinen an oder importiere sie?', 'SACHBEARBEITUNG'),
    ('Wie lege ich Kunden an oder importiere sie?', 'ADMINISTRATOR'),
    ('Wie lege ich Kunden an oder importiere sie?', 'SACHBEARBEITUNG'),
    ('Wie läuft eine Reservierung ab?', 'KUNDE'),
    ('Wie storniere ich eine Reservierung?', 'KUNDE'),
    ('Wie wird der Mietpreis berechnet?', 'KUNDE'),
    ('Wie wird der Mietpreis berechnet?', 'ADMINISTRATOR'),
    ('Wie wird der Mietpreis berechnet?', 'SACHBEARBEITUNG'),
    ('Meine Anfrage wurde abgelehnt – was nun?', 'KUNDE'),
    ('Wie ändere ich meine Anschrift oder Kontaktdaten?', 'KUNDE'),
    ('Wie ändere ich mein Passwort?', 'ADMINISTRATOR'),
    ('Wie ändere ich mein Passwort?', 'SACHBEARBEITUNG'),
    ('Wie ändere ich mein Passwort?', 'BUCHHALTUNG'),
    ('Wie ändere ich mein Passwort?', 'KUNDE'),
    ('Was passiert mit meinen Daten im Chat?', 'ADMINISTRATOR'),
    ('Was passiert mit meinen Daten im Chat?', 'SACHBEARBEITUNG'),
    ('Was passiert mit meinen Daten im Chat?', 'BUCHHALTUNG'),
    ('Was passiert mit meinen Daten im Chat?', 'KUNDE'),
    ('Wie erreiche ich den Maschinenverleih?', 'ADMINISTRATOR'),
    ('Wie erreiche ich den Maschinenverleih?', 'SACHBEARBEITUNG'),
    ('Wie erreiche ich den Maschinenverleih?', 'BUCHHALTUNG'),
    ('Wie erreiche ich den Maschinenverleih?', 'KUNDE'),
    ('Welche Maschinen und Standorte gibt es?', 'ADMINISTRATOR'),
    ('Welche Maschinen und Standorte gibt es?', 'SACHBEARBEITUNG'),
    ('Welche Maschinen und Standorte gibt es?', 'BUCHHALTUNG'),
    ('Welche Maschinen und Standorte gibt es?', 'KUNDE'),
    ('Welche Maschinen sind neu?', 'ADMINISTRATOR'),
    ('Welche Maschinen sind neu?', 'SACHBEARBEITUNG'),
    ('Welche Maschinen sind neu?', 'BUCHHALTUNG'),
    ('Welche Maschinen sind neu?', 'KUNDE')
) AS z(frage, rolle) ON z.frage = neu.frage;

COMMIT;
