-- Migration 007: Ticketsystem (US 17, Stufe 1 / MVP)
--
-- 1. ticket: Anliegen von Kunden zu ihren Reservierungen (Stoerung, Schaden, Reklamation, Rechnungsfrage,
--    allgemeine Frage) sowie interne Vorgaenge der Mitarbeiter (Rueckgabe-Abweichung zu einer bestaetigten
--    Reservierung, Werkstattauftrag zu einer Maschine ohne Kundenbezug).
-- 2. ticket_nachricht: unveraenderlicher Verlauf aus oeffentlichen Nachrichten (Kunde und Sachbearbeitung)
--    und internen Notizen (intern = TRUE, wie kunde.bemerkung fuer Kunden nie sichtbar).
-- 3. Rechte fuer den Datenbank-Benutzer der Anwendung auf dem Server (wie in 003 und 006).
--
-- Ausfuehren: einmalig NACH 006_hilfe_assistent.sql, als Schema-Besitzer (fynn) - BEVOR die neue Version
-- auf den Server kommt (ohne die Tabellen startet die Anwendung mit den neuen Funktionen nicht).
--   Server: von Hand in DataGrip oder psql
--   CI:     automatisch in .github/workflows/test.yml (alle Dateien in db/migrationen/ der Nummer nach)
-- Das Skript darf gefahrlos mehrfach laufen und laeuft in EINER Transaktion.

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
