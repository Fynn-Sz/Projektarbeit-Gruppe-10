package de.projektarbeit.maschinenverleih.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import jakarta.persistence.LockModeType;

public interface ReservierungRepository extends JpaRepository<Reservierung, Long> {

    /** Belegt = feste Buchung ODER offene Anfrage (sonst koennten zwei Kunden denselben Zeitraum anfragen). */
    @Query("""
            SELECT COUNT(r) > 0 FROM Reservierung r
            WHERE r.maschine.id = :maschineId
              AND r.status IN (de.projektarbeit.maschinenverleih.model.ReservierungsStatus.ANGEFRAGT,
                               de.projektarbeit.maschinenverleih.model.ReservierungsStatus.BESTAETIGT)
              AND r.von <= :bis AND r.bis >= :von
            """)
    boolean istBelegt(Long maschineId, LocalDate von, LocalDate bis);

    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.kunde JOIN FETCH r.maschine m JOIN FETCH m.standort
            WHERE (:kundeId IS NULL OR r.kunde.id = :kundeId)
            ORDER BY r.von DESC
            """)
    List<Reservierung> suche(Long kundeId);

    boolean existsByMaschineId(Long maschineId);

    long countByStatus(ReservierungsStatus status);

    /**
     * Laedt die Reservierung und sperrt die Zeile (SELECT ... FOR UPDATE), bis die Transaktion endet.
     * So koennen z. B. "Kunde zieht Anfrage zurueck" und "Sachbearbeitung bestaetigt" nicht gleichzeitig
     * gewinnen - die zweite Aenderung sieht den neuen Status und wird abgelehnt.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservierung r WHERE r.id = :id")
    Optional<Reservierung> findeUndSperre(Long id);

    /**
     * Abrechnung: alle Reservierungen, die den Zeitraum mindestens einen Tag beruehren (auch stornierte -
     * die listet der Export gesondert auf). Kunde und Maschine werden gleich mitgeladen (kein N+1).
     */
    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.kunde JOIN FETCH r.maschine
            WHERE r.von <= :bis AND r.bis >= :von
            ORDER BY r.von, r.id
            """)
    List<Reservierung> imZeitraum(LocalDate von, LocalDate bis);

    /**
     * Auswertung (Hilfe-Assistent): wie {@link #imZeitraum}, zusaetzlich mit Kategorie und Standort der Maschine,
     * damit nach beidem gruppiert werden kann - alles in einer Abfrage.
     */
    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.kunde JOIN FETCH r.maschine m JOIN FETCH m.kategorie JOIN FETCH m.standort
            WHERE r.von <= :bis AND r.bis >= :von
            ORDER BY r.von, r.id
            """)
    List<Reservierung> fuerAuswertung(LocalDate von, LocalDate bis);

    /** Hilfe-Assistent: Reservierungen eines Kunden mit Maschine und Standort, neueste zuerst. */
    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.maschine m JOIN FETCH m.standort
            WHERE r.kunde.id = :kundeId
            ORDER BY r.von DESC, r.id DESC
            """)
    List<Reservierung> vonKunde(Long kundeId);

    /** Hilfe-Assistent: zu wem gehoert die Reservierung? (fuer die Rechtepruefung, ohne die Reservierung zu laden) */
    @Query("SELECT r.kunde.id FROM Reservierung r WHERE r.id = :id")
    Optional<Long> kundeIdVon(Long id);

    /** Hilfe-Assistent: eine Reservierung mit Kunde, Maschine und Standort. */
    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.kunde JOIN FETCH r.maschine m JOIN FETCH m.standort
            WHERE r.id = :id
            """)
    Optional<Reservierung> mitDetails(Long id);

    /** Hilfe-Assistent: die aeltesten offenen Anfragen zuerst (wer am laengsten wartet). */
    @Query("""
            SELECT r FROM Reservierung r
            JOIN FETCH r.kunde JOIN FETCH r.maschine m JOIN FETCH m.standort
            WHERE r.status = de.projektarbeit.maschinenverleih.model.ReservierungsStatus.ANGEFRAGT
            ORDER BY r.erstelltAm, r.id
            """)
    List<Reservierung> offeneAnfragenAeltesteZuerst();
}
