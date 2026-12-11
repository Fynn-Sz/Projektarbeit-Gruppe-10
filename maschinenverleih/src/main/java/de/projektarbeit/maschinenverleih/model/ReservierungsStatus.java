package de.projektarbeit.maschinenverleih.model;

/**
 * Lebenslauf einer Reservierung:
 * <pre>
 *  Kunde fragt an ──> ANGEFRAGT ──(Sachbearbeitung bestaetigt)──> BESTAETIGT ──> (STORNIERT)
 *                         │  └──(Sachbearbeitung lehnt ab, mit Grund)──> ABGELEHNT
 *                         └──(Kunde zieht zurueck)──> STORNIERT
 *  Mitarbeiter bucht fuer einen Kunden ──> direkt BESTAETIGT
 * </pre>
 * ANGEFRAGT und BESTAETIGT blockieren die Maschine im Zeitraum, ABGELEHNT und STORNIERT geben sie frei.
 */
public enum ReservierungsStatus {
    ANGEFRAGT("Angefragt"),
    BESTAETIGT("Bestätigt"),
    ABGELEHNT("Abgelehnt"),
    STORNIERT("Storniert");

    // Anzeigename fuer die Weboberflaeche (in der API bleibt der Name der Konstante)
    private final String bezeichnung;

    ReservierungsStatus(String bezeichnung) {
        this.bezeichnung = bezeichnung;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }

    /** Offene Anfrage oder feste Buchung: Die Maschine ist im Zeitraum belegt, und stornieren ist noch moeglich. */
    public boolean istAktiv() {
        return this == ANGEFRAGT || this == BESTAETIGT;
    }
}
