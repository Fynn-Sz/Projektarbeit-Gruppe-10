package de.projektarbeit.maschinenverleih.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.Ticket;
import jakarta.persistence.LockModeType;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    /**
     * Laedt das Ticket mit Zeilensperre (SELECT ... FOR UPDATE), bis die Transaktion endet.
     * Ohne OUTER JOIN, weil PostgreSQL keine Sperre auf der optionalen Seite eines LEFT JOIN erlaubt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.id = :id")
    Optional<Ticket> findeUndSperre(Long id);

    /** Ein Ticket mit allen verknuepften Stammdaten fuer die Detailansicht (kein N+1). */
    @Query("""
            SELECT t FROM Ticket t
            LEFT JOIN FETCH t.kunde
            LEFT JOIN FETCH t.reservierung
            LEFT JOIN FETCH t.maschine
            JOIN FETCH t.erstelltVon ev
            LEFT JOIN FETCH ev.kunde
            LEFT JOIN FETCH t.zustaendig
            WHERE t.id = :id
            """)
    Optional<Ticket> mitDetails(Long id);

    /** Alle Tickets fuer die Mitarbeiterliste, neueste zuerst (Feinsortierung je Ansicht im Service). */
    @Query("""
            SELECT t FROM Ticket t
            LEFT JOIN FETCH t.kunde
            LEFT JOIN FETCH t.reservierung
            LEFT JOIN FETCH t.maschine
            JOIN FETCH t.erstelltVon ev
            LEFT JOIN FETCH ev.kunde
            LEFT JOIN FETCH t.zustaendig
            ORDER BY t.erstelltAm DESC, t.id DESC
            """)
    List<Ticket> alleMitDetails();

    /** Nur die Anliegen eines bestimmten Kunden, letzte Aktivitaet zuerst. */
    @Query("""
            SELECT t FROM Ticket t
            LEFT JOIN FETCH t.kunde
            LEFT JOIN FETCH t.reservierung
            LEFT JOIN FETCH t.maschine
            JOIN FETCH t.erstelltVon ev
            LEFT JOIN FETCH ev.kunde
            LEFT JOIN FETCH t.zustaendig
            WHERE t.kunde.id = :kundeId
            ORDER BY t.geaendertAm DESC, t.id DESC
            """)
    List<Ticket> vonKunde(Long kundeId);

    /** Tickets zu einer Reservierung (fuer die Anzeige auf der Reservierungs-Detailseite). */
    @Query("""
            SELECT t FROM Ticket t
            LEFT JOIN FETCH t.kunde
            LEFT JOIN FETCH t.reservierung
            LEFT JOIN FETCH t.maschine
            JOIN FETCH t.erstelltVon ev
            LEFT JOIN FETCH ev.kunde
            LEFT JOIN FETCH t.zustaendig
            WHERE t.reservierung.id = :reservierungId
            ORDER BY t.erstelltAm DESC, t.id DESC
            """)
    List<Ticket> zuReservierung(Long reservierungId);

    @Query("SELECT COUNT(t) > 0 FROM Ticket t WHERE t.maschine.id = :maschineId")
    boolean existsByMaschineId(Long maschineId);

    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.status IN (de.projektarbeit.maschinenverleih.model.TicketStatus.NEU,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.IN_BEARBEITUNG,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.WARTET_AUF_KUNDE)
            """)
    long anzahlOffen();

    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.status IN (de.projektarbeit.maschinenverleih.model.TicketStatus.NEU,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.IN_BEARBEITUNG,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.WARTET_AUF_KUNDE)
              AND t.zustaendig IS NULL
            """)
    long anzahlOffenNichtZugewiesen();

    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.status IN (de.projektarbeit.maschinenverleih.model.TicketStatus.NEU,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.IN_BEARBEITUNG,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.WARTET_AUF_KUNDE)
              AND t.prioritaet = de.projektarbeit.maschinenverleih.model.TicketPrioritaet.KRITISCH
            """)
    long anzahlOffenKritisch();

    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.kunde.id = :kundeId
              AND t.status IN (de.projektarbeit.maschinenverleih.model.TicketStatus.WARTET_AUF_KUNDE,
                               de.projektarbeit.maschinenverleih.model.TicketStatus.GELOEST)
            """)
    long anzahlWartetAufKunde(Long kundeId);
}
