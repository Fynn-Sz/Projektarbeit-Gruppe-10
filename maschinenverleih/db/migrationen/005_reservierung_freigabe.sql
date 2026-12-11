-- Migration 005: Freigabe von Kundenanfragen durch die Sachbearbeitung
--
-- Bisher war jede Reservierung sofort verbindlich. Jetzt gilt:
--   Kunde bucht selbst      -> Status ANGEFRAGT (Maschine ist vorgemerkt), die Sachbearbeitung
--                              bestaetigt (BESTAETIGT) oder lehnt mit Begruendung ab (ABGELEHNT)
--   Mitarbeiter bucht       -> weiterhin sofort BESTAETIGT
-- ANGEFRAGT gab es im Schema schon, neu sind der Status ABGELEHNT und die Spalte ablehnungsgrund.
-- Bestehende Reservierungen bleiben unveraendert.
--
-- Ausfuehren: einmalig NACH 004_rollen_und_preis.sql, als Schema-Besitzer (fynn), BEVOR die neue Version
-- auf den Server kommt.
--   Server: von Hand in DataGrip oder psql
--   CI:     automatisch in .github/workflows/test.yml (alle Dateien in db/migrationen/ der Nummer nach)
-- Das Skript darf gefahrlos mehrfach laufen und laeuft in EINER Transaktion.

SET search_path TO maschinenverleih;

BEGIN;

ALTER TABLE reservierung DROP CONSTRAINT IF EXISTS ck_reservierung_status;
ALTER TABLE reservierung ADD CONSTRAINT ck_reservierung_status
    CHECK (status IN ('ANGEFRAGT', 'BESTAETIGT', 'ABGELEHNT', 'STORNIERT'));

ALTER TABLE reservierung ADD COLUMN IF NOT EXISTS ablehnungsgrund VARCHAR(500);

-- Abgelehnt immer MIT Begruendung (der Kunde soll wissen, warum), alle anderen Status OHNE
ALTER TABLE reservierung DROP CONSTRAINT IF EXISTS ck_reservierung_ablehnungsgrund;
ALTER TABLE reservierung ADD CONSTRAINT ck_reservierung_ablehnungsgrund
    CHECK ((status = 'ABGELEHNT') = (ablehnungsgrund IS NOT NULL AND btrim(ablehnungsgrund) <> ''));

-- Die Sachbearbeitung fragt regelmaessig "alle offenen Anfragen" ab
CREATE INDEX IF NOT EXISTS ix_reservierung_angefragt ON reservierung (von) WHERE status = 'ANGEFRAGT';

COMMIT;
