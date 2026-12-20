package de.projektarbeit.maschinenverleih.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.TicketNachricht;

public interface TicketNachrichtRepository extends JpaRepository<TicketNachricht, Long> {

    /**
     * Ausschliesslich oeffentliche Nachrichten fuer die Kundenansicht: Interne Notizen werden fuer Kunden
     * gar nicht erst aus der Datenbank geladen.
     */
    @Query("""
            SELECT n FROM TicketNachricht n
            JOIN FETCH n.verfasser v
            LEFT JOIN FETCH v.kunde
            WHERE n.ticket.id = :ticketId AND n.intern = false
            ORDER BY n.erstelltAm ASC, n.id ASC
            """)
    List<TicketNachricht> oeffentlicheZuTicket(Long ticketId);

    /** Kompletter Verlauf einschliesslich interner Notizen fuer Mitarbeiter. */
    @Query("""
            SELECT n FROM TicketNachricht n
            JOIN FETCH n.verfasser v
            LEFT JOIN FETCH v.kunde
            WHERE n.ticket.id = :ticketId
            ORDER BY n.erstelltAm ASC, n.id ASC
            """)
    List<TicketNachricht> alleZuTicket(Long ticketId);
}
