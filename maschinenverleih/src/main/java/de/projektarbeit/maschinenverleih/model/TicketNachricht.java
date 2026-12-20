package de.projektarbeit.maschinenverleih.model;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Unveraenderlicher Eintrag im Verlauf eines Tickets (US 17): entweder eine oeffentliche Nachricht
 * ({@code intern = false}) oder eine interne Notiz der Mitarbeiter ({@code intern = true}).
 */
@Entity
@Table(name = "ticket_nachricht")
public class TicketNachricht {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id")
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "verfasser_id")
    private Benutzer verfasser;

    private String text;
    private boolean intern;
    private LocalDateTime erstelltAm;

    protected TicketNachricht() {
    }

    public TicketNachricht(Ticket ticket, Benutzer verfasser, String text, boolean intern) {
        this.ticket = ticket;
        this.verfasser = verfasser;
        this.text = text;
        this.intern = intern;
    }

    @PrePersist
    void vorDemSpeichern() {
        if (erstelltAm == null) {
            erstelltAm = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public Benutzer getVerfasser() {
        return verfasser;
    }

    public String getText() {
        return text;
    }

    public boolean isIntern() {
        return intern;
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }

    @Override
    public String toString() {
        return "TicketNachricht[id=" + id + ", ticketId=" + (ticket == null ? null : ticket.getId())
                + ", intern=" + intern + "]";
    }
}
