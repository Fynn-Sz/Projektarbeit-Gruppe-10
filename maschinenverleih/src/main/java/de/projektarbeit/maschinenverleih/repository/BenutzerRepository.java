package de.projektarbeit.maschinenverleih.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import jakarta.persistence.LockModeType;

public interface BenutzerRepository extends JpaRepository<Benutzer, Long> {

    Optional<Benutzer> findByBenutzernameIgnoreCase(String benutzername);

    boolean existsByBenutzernameIgnoreCase(String benutzername);

    boolean existsByRolle(Rolle rolle);

    /** Fuer die Benutzerliste: der verknuepfte Kunde kommt in derselben Abfrage mit (LEFT JOIN). */
    @EntityGraph(attributePaths = "kunde")
    List<Benutzer> findAllByOrderByBenutzernameAsc();

    /**
     * Hat dieser Kunde schon ein Benutzerkonto? (Spalte kunde_id ist UNIQUE)
     * Der Unterstrich erzwingt den Weg ueber die Beziehung (kunde.id) - ohne ihn haelt Spring Data
     * den Getter Benutzer.getKundeId() fuer ein eigenes Feld, das Hibernate nicht kennt.
     */
    boolean existsByKunde_Id(Long kundeId);

    /** Wie {@link #existsByKunde_Id(Long)}, aber ohne das gerade bearbeitete Konto. */
    boolean existsByKunde_IdAndIdNot(Long kundeId, Long id);

    /** Kunden, die bereits ein Benutzerkonto haben - fuer die Auswahl "freie Kunden" im Formular. */
    @Query("SELECT b.kunde.id FROM Benutzer b WHERE b.kunde IS NOT NULL")
    List<Long> vergebeneKundenIds();

    long countByRolleAndAktivTrue(Rolle rolle);

    /**
     * Alle aktiven Administratorkonten - und sperrt diese Zeilen (SELECT ... FOR UPDATE), bis die Transaktion endet.
     * Wie MaschineRepository.findeUndSperre: Zwei gleichzeitige Anfragen, die die letzten beiden
     * Administratorkonten deaktivieren oder herabstufen wollen, laufen dadurch nacheinander - die zweite
     * sieht danach nur noch ein aktives Administratorkonto und wird abgelehnt.
     * ORDER BY: Alle Anfragen sperren die Zeilen in derselben Reihenfolge - so koennen sie sich nicht
     * gegenseitig blockieren (Deadlock).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM Benutzer b
            WHERE b.rolle = de.projektarbeit.maschinenverleih.model.Rolle.ADMINISTRATOR AND b.aktiv = true
            ORDER BY b.id
            """)
    List<Benutzer> findeUndSperreAktiveAdministratoren();
}
