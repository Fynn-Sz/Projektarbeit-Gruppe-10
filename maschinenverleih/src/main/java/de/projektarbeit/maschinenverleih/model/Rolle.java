package de.projektarbeit.maschinenverleih.model;

/**
 * Rolle eines Benutzerkontos. Gespeichert wird der Name der Konstante (Spalte benutzer.rolle).
 * Welche Rolle was darf, regelt Ticket 2; hier gibt es nur die Werte.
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
