-- Migration 004: Rollensystem mit vier Rollen und Preis-Snapshot je Reservierung (Ticket 2 zu US 8)
--
-- 1. Rollen: Aus "VERWALTUNG" werden drei Mitarbeiterrollen mit klar getrennten Rechten
--      ADMINISTRATOR   - alle Rechte, als einzige Rolle Benutzerverwaltung und REST-API
--      SACHBEARBEITUNG - Tagesgeschaeft: Maschinen, Kunden, Reservierungen fuer alle Kunden
--      BUCHHALTUNG     - nur lesen + Abrechnungsexport
--    KUNDE bleibt unveraendert. Welche Rolle was darf, steht im Code (Enum Rolle) - in der Datenbank steht
--    nur, welche Rolle ein Konto hat. Bisherige Verwaltungskonten werden zu Administratoren, damit niemand
--    Rechte verliert und der Schutz "letzter aktiver Administrator" weiter greift.
-- 2. Preis-Snapshot: Jede Reservierung merkt sich den Tagesmietpreis zum Zeitpunkt der Buchung. Sonst
--    wuerde eine spaetere Preisaenderung an der Maschine rueckwirkend alle alten Reservierungen und damit
--    die Abrechnung veraendern. Bestehende Reservierungen bekommen einmalig den aktuellen Preis ihrer Maschine.
-- 3. Audit-Log: neue Aktion EXPORTIERT (jeder Abrechnungsexport wird protokolliert).
--
-- Ausfuehren: einmalig NACH 003_benutzer_anmeldung.sql, als Schema-Besitzer (fynn) - und zwar
-- BEVOR die Version mit den neuen Rollen auf den Server kommt (die alte Rolle VERWALTUNG kennt der Code nicht mehr).
--   Server: von Hand in DataGrip oder psql
--   CI:     automatisch in .github/workflows/test.yml (alle Dateien in db/migrationen/ der Nummer nach)
-- Das Skript darf gefahrlos mehrfach laufen. Alles laeuft in EINER Transaktion: Bei einem Fehler bleibt
-- die Datenbank unveraendert.

SET search_path TO maschinenverleih;

BEGIN;

-- 1. Rollen ------------------------------------------------------------------------------------------
-- Erst die alten Regeln entfernen, dann umbenennen, dann die neuen Regeln setzen
ALTER TABLE benutzer DROP CONSTRAINT IF EXISTS ck_benutzer_rolle;
ALTER TABLE benutzer DROP CONSTRAINT IF EXISTS ck_benutzer_kunde_bezug;

UPDATE benutzer SET rolle = 'ADMINISTRATOR' WHERE rolle = 'VERWALTUNG';

ALTER TABLE benutzer ADD CONSTRAINT ck_benutzer_rolle
    CHECK (rolle IN ('ADMINISTRATOR', 'SACHBEARBEITUNG', 'BUCHHALTUNG', 'KUNDE'));

-- Nur Kundenkonten gehoeren zu einem Kunden; Mitarbeiterkonten haben keinen Kundenbezug
ALTER TABLE benutzer ADD CONSTRAINT ck_benutzer_kunde_bezug CHECK (
    (rolle = 'KUNDE' AND kunde_id IS NOT NULL)
    OR (rolle <> 'KUNDE' AND kunde_id IS NULL)
);

-- 2. Preis-Snapshot -----------------------------------------------------------------------------------
ALTER TABLE reservierung ADD COLUMN IF NOT EXISTS tagesmietpreis NUMERIC(10,2);

-- Einmalig: bestehende Reservierungen mit dem aktuellen Preis ihrer Maschine fuellen
UPDATE reservierung r
SET tagesmietpreis = m.tagesmietpreis
FROM maschine m
WHERE m.id = r.maschine_id AND r.tagesmietpreis IS NULL;

ALTER TABLE reservierung ALTER COLUMN tagesmietpreis SET NOT NULL;

ALTER TABLE reservierung DROP CONSTRAINT IF EXISTS ck_reservierung_tagesmietpreis;
ALTER TABLE reservierung ADD CONSTRAINT ck_reservierung_tagesmietpreis CHECK (tagesmietpreis >= 0);

-- Abrechnung sucht Reservierungen nach Zeitraum (alle Maschinen)
CREATE INDEX IF NOT EXISTS ix_reservierung_zeitraum ON reservierung (von, bis);

-- 3. Audit-Log ----------------------------------------------------------------------------------------
ALTER TABLE audit_log DROP CONSTRAINT IF EXISTS ck_audit_log_aktion;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_aktion CHECK (
    aktion IN (
        'ANGELEGT',
        'GEAENDERT',
        'GELOESCHT',
        'IMPORTIERT',
        'EXPORTIERT',
        'ANMELDUNG_FEHLGESCHLAGEN',
        'KONTO_GESPERRT',
        'PASSWORT_GEAENDERT',
        'ZUGRIFF_VERWEIGERT'
    )
);

COMMIT;
