-- Beispieldaten fuer die lokale Entwicklung und die CI-Testdatenbank - NICHT fuer den Server.
-- Wird bei Bedarf von Hand nach schema.sql und den Skripten in db/migrationen/ ausgefuehrt.
-- "ON CONFLICT DO NOTHING": Datensaetze, die es schon gibt, werden nicht erneut eingefuegt.

SET search_path TO maschinenverleih;

INSERT INTO kategorie (name) VALUES
    ('Bagger'), ('Verdichter'), ('Arbeitsbuehne'), ('Radlader')
ON CONFLICT DO NOTHING;

INSERT INTO standort (name, strasse, plz, ort) VALUES
    ('Bielefeld',  'Industriestrasse 12', '33602', 'Bielefeld'),
    ('Guetersloh', 'Carl-Miele-Strasse 5', '33332', 'Guetersloh')
ON CONFLICT DO NOTHING;

INSERT INTO maschine (inventarnummer, bezeichnung, kategorie_id, standort_id, hersteller, baujahr,
                      betriebsstunden, wartungsintervall_std, tagesmietpreis, garantie_bis)
SELECT v.inventarnummer, v.bezeichnung, k.id, s.id, v.hersteller, v.baujahr,
       v.betriebsstunden, v.wartungsintervall_std, v.tagesmietpreis, v.garantie_bis
FROM (VALUES
    ('M-0001', 'Minibagger CAT 301.7',        'Bagger',        'Bielefeld',  'Caterpillar', 2019, 1250, 500, 89.00,  DATE '2025-06-30'),
    ('M-0002', 'Ruettelplatte BPU 2540',      'Verdichter',    'Bielefeld',  'Wacker Neuson', 2021, 340, 200, 39.00,  DATE '2027-03-31'),
    ('M-0003', 'Scherenbuehne Genie GS-1932', 'Arbeitsbuehne', 'Guetersloh', 'Genie',       2017, 2100, 250, 119.00, NULL)
) AS v(inventarnummer, bezeichnung, kategorie, standort, hersteller, baujahr,
       betriebsstunden, wartungsintervall_std, tagesmietpreis, garantie_bis)
JOIN kategorie k ON k.name = v.kategorie
JOIN standort s ON s.name = v.standort
ON CONFLICT DO NOTHING;

-- Nummer K-0001, weil K-1001 ff. die Kundennummern aus dem Altsystem sind (siehe Kunden-Import)
INSERT INTO kunde (kundennummer, kundentyp, firma, anrede, vorname, nachname, email, telefon, strasse, plz, ort, ust_id) VALUES
    ('K-0001', 'GEWERBE', 'Mustermann Bau GmbH', 'HERR', 'Max', 'Mustermann', 'max@mustermann-bau.de', '0521 123456',
     'Hauptstrasse 1', '33602', 'Bielefeld', 'DE123456789')
ON CONFLICT DO NOTHING;

-- Eigene Begriffe des Hilfe-Assistenten (Tabelle aus Migration 006, gepflegt unter /assistent):
-- so nennen Kunden die Kategorien oft. Begriffe vereinheitlicht: klein, ae statt ä, ein Wort.
INSERT INTO chat_synonym (begriff, kategorie_id)
SELECT v.begriff, k.id
FROM (VALUES
    ('hebebuehne', 'Arbeitsbuehne'),
    ('hubsteiger', 'Arbeitsbuehne'),
    ('steiger',    'Arbeitsbuehne'),
    ('ruettler',   'Verdichter'),
    ('walze',      'Verdichter')
) AS v(begriff, kategorie)
JOIN kategorie k ON k.name = v.kategorie
ON CONFLICT DO NOTHING;

INSERT INTO chat_synonym (begriff, standort_id)
SELECT 'gt', s.id FROM standort s WHERE s.name = 'Guetersloh'
ON CONFLICT DO NOTHING;

INSERT INTO chat_synonym (begriff, ersatz) VALUES ('tagessatz', 'tagesmiete')
ON CONFLICT DO NOTHING;
