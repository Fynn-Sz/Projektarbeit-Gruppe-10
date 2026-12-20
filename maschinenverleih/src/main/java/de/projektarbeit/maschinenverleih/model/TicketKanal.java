package de.projektarbeit.maschinenverleih.model;

/**
 * Eingangskanal eines Tickets (US 17) - rein zur Information fuer Mitarbeiter, vom Server bestimmt.
 */
public enum TicketKanal {

    PORTAL("Kundenportal"),
    ASSISTENT("Hilfe-Assistent"),
    TELEFON("Telefon / Schalter"),
    INTERN("Intern");

    private final String bezeichnung;

    TicketKanal(String bezeichnung) {
        this.bezeichnung = bezeichnung;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }
}
