package de.projektarbeit.maschinenverleih.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.ChatSynonym;

public interface ChatSynonymRepository extends JpaRepository<ChatSynonym, Long> {

    /** Alle Begriffe mit Kategorie bzw. Standort in einer Abfrage, alphabetisch. */
    @Query("""
            SELECT s FROM ChatSynonym s LEFT JOIN FETCH s.kategorie LEFT JOIN FETCH s.standort
            ORDER BY s.begriff
            """)
    List<ChatSynonym> alleSortiert();

    boolean existsByBegriff(String begriff);
}
