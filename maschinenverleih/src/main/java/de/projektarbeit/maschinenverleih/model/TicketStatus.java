package de.projektarbeit.maschinenverleih.model;

/**
 * Lebenszyklus eines Tickets (US 17):
 * <pre>
 *   NEU ──> IN_BEARBEITUNG &lt;──&gt; WARTET_AUF_KUNDE ──> GELOEST ──> GESCHLOSSEN
 * </pre>
 * Mitarbeiter und Kunden sehen unterschiedliche Bezeichnungen; GESCHLOSSEN ist endgueltig schreibgeschuetzt.
 */
public enum TicketStatus {

    NEU("Neu", "Eingegangen", true),
    IN_BEARBEITUNG("In Bearbeitung", "In Bearbeitung", true),
    WARTET_AUF_KUNDE("Wartet auf Kunde", "Wartet auf Ihre Antwort", true),
    GELOEST("Gelöst", "Gelöst – bitte prüfen", false),
    GESCHLOSSEN("Geschlossen", "Abgeschlossen", false);

    private final String bezeichnung;
    private final String kundenBezeichnung;
    private final boolean offen;

    TicketStatus(String bezeichnung, String kundenBezeichnung, boolean offen) {
        this.bezeichnung = bezeichnung;
        this.kundenBezeichnung = kundenBezeichnung;
        this.offen = offen;
    }

    /** Bezeichnung fuer Mitarbeiter. */
    public String getBezeichnung() {
        return bezeichnung;
    }

    /** Bezeichnung in der Kundenoberflaeche ("Meine Anliegen"). */
    public String getKundenBezeichnung() {
        return kundenBezeichnung;
    }

    public String bezeichnungFuer(boolean mitarbeiter) {
        return mitarbeiter ? bezeichnung : kundenBezeichnung;
    }

    /** Offen im Sinne der Arbeitsliste (NEU, IN_BEARBEITUNG, WARTET_AUF_KUNDE). */
    public boolean istOffen() {
        return offen;
    }

    /** Beim Kunden ist eine Rueckmeldung gefragt (Antwort offen oder Loesung zu pruefen). */
    public boolean wartetAufKundenRueckmeldung() {
        return this == WARTET_AUF_KUNDE || this == GELOEST;
    }
}
