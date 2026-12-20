package de.projektarbeit.maschinenverleih.dto;

import de.projektarbeit.maschinenverleih.model.TicketNachricht;

/**
 * Auszug einer Ticket-Nachricht oder internen Notiz fuer das Audit-Log - bewusst OHNE den Nachrichtentext
 * (Datenminimierung).
 */
public record TicketNachrichtProtokoll(
        Long id,
        Long ticketId,
        boolean intern,
        String verfasser) {

    public static TicketNachrichtProtokoll von(TicketNachricht nachricht) {
        return new TicketNachrichtProtokoll(
                nachricht.getId(),
                nachricht.getTicket().getId(),
                nachricht.isIntern(),
                nachricht.getVerfasser().getBenutzername());
    }
}
