package de.projektarbeit.maschinenverleih.model;

/**
 * Rolle eines Benutzerkontos. Gespeichert wird der Name der Konstante (Spalte benutzer.rolle).
 * Was jede Rolle darf, legt SecurityConfig (Bereiche) und ZugriffsPruefung (einzelne Datensaetze) fest:
 * VERWALTUNG betreut den gesamten Verleih, KUNDE sieht nur eigene Daten und bucht nur fuer sich selbst.
 */
public enum Rolle {
    VERWALTUNG("Verwaltung"),
    KUNDE("Kunde");

    private final String bezeichnung;

    Rolle(String bezeichnung) {
        this.bezeichnung = bezeichnung;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }
}
