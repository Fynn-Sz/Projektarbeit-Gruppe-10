package de.projektarbeit.maschinenverleih.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.ChatFaq;

public interface ChatFaqRepository extends JpaRepository<ChatFaq, Long> {

    /** Alle Fragen mit Zielgruppen in einer Abfrage (kein N+1), sortiert wie im Chat. */
    @Query("""
            SELECT DISTINCT f FROM ChatFaq f LEFT JOIN FETCH f.zielgruppen
            ORDER BY f.reihenfolge, f.id
            """)
    List<ChatFaq> alleSortiert();

    Optional<ChatFaq> findByFrageIgnoreCase(String frage);

    boolean existsByFrageIgnoreCase(String frage);

    boolean existsByFrageIgnoreCaseAndIdNot(String frage, Long id);
}
