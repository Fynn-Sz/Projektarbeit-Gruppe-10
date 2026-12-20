package de.projektarbeit.maschinenverleih.dto;

import java.time.LocalDateTime;

import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.model.TicketNachricht;

/**
 * Ein Eintrag im Verlauf eines Tickets fuer die Oberflaeche. In der Kundensicht steht als Verfasser einer
 * Mitarbeiterantwort immer "Antwort der Sachbearbeitung" - nie der Benutzername des Mitarbeiters.
 */
public record TicketNachrichtResponse(
        Long id,
        Long ticketId,
        String verfasser,
        String text,
        boolean intern,
        LocalDateTime erstelltAm) {

    public static TicketNachrichtResponse von(TicketNachricht n, boolean fuerMitarbeiter) {
        var konto = n.getVerfasser();
        boolean vomKunden = konto.getRolle() == Rolle.KUNDE;
        String verfasser;
        if (fuerMitarbeiter) {
            verfasser = vomKunden && konto.getKunde() != null
                    ? "Kunde: " + konto.getKunde().getAnzeigename()
                    : konto.getBenutzername();
        } else {
            verfasser = vomKunden ? "Ihre Nachricht" : "Antwort der Sachbearbeitung";
        }
        return new TicketNachrichtResponse(
                n.getId(),
                n.getTicket().getId(),
                verfasser,
                n.getText(),
                n.isIntern(),
                n.getErstelltAm());
    }
}
