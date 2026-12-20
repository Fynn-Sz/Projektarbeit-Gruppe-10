package de.projektarbeit.maschinenverleih.dto;

import java.time.LocalDateTime;

import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.model.TicketTyp;

/**
 * Auszug eines Tickets fuer das Audit-Log - bewusst OHNE Freitexte (kein Betreff, keine Beschreibung,
 * keine Loesung; Datenminimierung).
 */
public record TicketProtokoll(
        Long id,
        TicketTyp typ,
        TicketStatus status,
        TicketPrioritaet prioritaet,
        TicketKanal kanal,
        Long kundeId,
        Long reservierungId,
        Long maschineId,
        String zustaendig,
        LocalDateTime geloestAm,
        LocalDateTime geschlossenAm) {

    public static TicketProtokoll von(Ticket ticket) {
        return new TicketProtokoll(
                ticket.getId(),
                ticket.getTyp(),
                ticket.getStatus(),
                ticket.getPrioritaet(),
                ticket.getKanal(),
                ticket.getKundeId(),
                ticket.getReservierungId(),
                ticket.getMaschineId(),
                ticket.getZustaendig() == null ? null : ticket.getZustaendig().getBenutzername(),
                ticket.getGeloestAm(),
                ticket.getGeschlossenAm());
    }
}
