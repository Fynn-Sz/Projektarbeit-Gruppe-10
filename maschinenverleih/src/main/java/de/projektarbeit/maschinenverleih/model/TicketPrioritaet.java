package de.projektarbeit.maschinenverleih.model;

/**
 * Dringlichkeit eines Tickets (US 17). Nur fuer Mitarbeiter sichtbar - beim Kunden berechnet der Server
 * die Prioritaet aus Vorgangsart und zwei Ja/Nein-Fragen.
 */
public enum TicketPrioritaet {

    KRITISCH("Kritisch (P1)", 1),
    HOCH("Hoch (P2)", 2),
    NORMAL("Normal (P3)", 3),
    NIEDRIG("Niedrig (P4)", 4);

    private final String bezeichnung;
    private final int rang;

    TicketPrioritaet(String bezeichnung, int rang) {
        this.bezeichnung = bezeichnung;
        this.rang = rang;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }

    /** Sortierrang fuer die Arbeitsliste: 1 (KRITISCH) zuerst, 4 (NIEDRIG) zuletzt. */
    public int getRang() {
        return rang;
    }

    /**
     * Berechnet die Prioritaet aus der Vorgangsart und den Antworten auf die Dringlichkeitsfragen:
     * Gefahr -> KRITISCH, Maschine steht im Einsatz -> HOCH, Maschinen-/Werkstattbezug -> NORMAL,
     * Rechnungs- oder allgemeine Frage -> NIEDRIG.
     */
    public static TicketPrioritaet berechne(TicketTyp typ, boolean maschineSteht, boolean gefahr) {
        if (gefahr) {
            return KRITISCH;
        }
        if (maschineSteht) {
            return HOCH;
        }
        return switch (typ) {
            case STOERUNG, SCHADEN, REKLAMATION, RUECKGABE, WERKSTATT -> NORMAL;
            case RECHNUNG, FRAGE -> NIEDRIG;
        };
    }
}
