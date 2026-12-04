-- Migration 003: Benutzerkonten fuer die Anmeldung (Ticket 1 zu US 8)
-- und Erweiterung des Audit-Logs um Sicherheitsereignisse (Fehlversuche, Kontosperre, Passwortwechsel).
--
-- Ausfuehren: einmalig NACH 002_kunde_anrede.sql, als Schema-Besitzer (fynn) - und zwar
-- BEVOR die Version mit Anmeldung auf den Server kommt (ohne Tabelle "benutzer" kann sich niemand anmelden).
--   Server: von Hand in DataGrip oder psql
--   CI:     automatisch in .github/workflows/test.yml (alle Dateien in db/migrationen/ der Nummer nach)
-- Das Skript darf gefahrlos mehrfach laufen (IF NOT EXISTS / DROP ... IF EXISTS).

SET search_path TO maschinenverleih;

-- 1. Benutzerkonten. Passwoerter stehen NIE im Klartext in der Datenbank, nur als BCrypt-Hash.
--    rolle/kunde_id: VERWALTUNG = Mitarbeiter (ohne Kundenbezug), KUNDE = genau ein Kunde.
--    Die Rechte je Rolle folgen in Ticket 2 - das Schema ist dafuer schon vorbereitet.
CREATE TABLE IF NOT EXISTS benutzer (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    benutzername          VARCHAR(50)  NOT NULL,
    passwort_hash         VARCHAR(255) NOT NULL,
    rolle                 VARCHAR(20)  NOT NULL,
    kunde_id              BIGINT,
    aktiv                 BOOLEAN      NOT NULL DEFAULT TRUE,
    fehlversuche          INTEGER      NOT NULL DEFAULT 0,
    gesperrt_bis          TIMESTAMP,
    passwort_geaendert_am TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    letzte_anmeldung      TIMESTAMP,
    erstellt_am           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_benutzer_benutzername UNIQUE (benutzername),
    CONSTRAINT uq_benutzer_kunde        UNIQUE (kunde_id),
    CONSTRAINT fk_benutzer_kunde        FOREIGN KEY (kunde_id) REFERENCES kunde (id),
    CONSTRAINT ck_benutzer_rolle        CHECK (rolle IN ('VERWALTUNG', 'KUNDE')),
    CONSTRAINT ck_benutzer_kunde_bezug  CHECK (
        (rolle = 'VERWALTUNG' AND kunde_id IS NULL)
        OR (rolle = 'KUNDE' AND kunde_id IS NOT NULL)
    ),
    CONSTRAINT ck_benutzer_fehlversuche CHECK (fehlversuche >= 0),
    -- Sicherung in der Datenbank gegen Klartext-Passwoerter: nur echte BCrypt- oder Argon2-Hashes zulassen
    CONSTRAINT ck_benutzer_passwort_hash CHECK (
        LENGTH(passwort_hash) >= 60
        AND (passwort_hash LIKE '$2a$%' OR passwort_hash LIKE '$2b$%' OR passwort_hash LIKE '$2y$%' OR passwort_hash LIKE '$argon2%')
    )
);

-- "Admin" und "admin" sind derselbe Benutzer (Anmeldung ignoriert Gross-/Kleinschreibung)
CREATE UNIQUE INDEX IF NOT EXISTS uq_benutzer_benutzername_lower ON benutzer (LOWER(benutzername));

-- 2. Audit-Log fuer Sicherheitsereignisse erweitern
--    - laengere Aktionsnamen (z. B. ANMELDUNG_FEHLGESCHLAGEN)
--    - datensatz_id optional: Fehlversuche mit unbekanntem Benutzernamen haben keinen Datensatz
ALTER TABLE audit_log ALTER COLUMN aktion TYPE VARCHAR(40);
ALTER TABLE audit_log ALTER COLUMN datensatz_id DROP NOT NULL;

ALTER TABLE audit_log DROP CONSTRAINT IF EXISTS ck_audit_log_aktion;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_aktion CHECK (
    aktion IN (
        'ANGELEGT',
        'GEAENDERT',
        'GELOESCHT',
        'IMPORTIERT',
        'ANMELDUNG_FEHLGESCHLAGEN',
        'KONTO_GESPERRT',
        'PASSWORT_GEAENDERT',
        'ZUGRIFF_VERWEIGERT'
    )
);

-- 3. Rechte fuer den Datenbank-Benutzer der Anwendung auf dem Server (nur Lesen/Schreiben, kein DDL).
--    In der CI gibt es diese Rolle nicht - dann wird der Schritt einfach uebersprungen.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'maschinenverleih_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON benutzer TO maschinenverleih_app;
    END IF;
END
$$;
