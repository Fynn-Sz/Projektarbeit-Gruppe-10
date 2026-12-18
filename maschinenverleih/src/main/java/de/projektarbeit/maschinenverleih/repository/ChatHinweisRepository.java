package de.projektarbeit.maschinenverleih.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import de.projektarbeit.maschinenverleih.model.ChatHinweis;

public interface ChatHinweisRepository extends JpaRepository<ChatHinweis, Long> {

    /** Hinweise, die an diesem Tag gelten (von und bis zaehlen mit). */
    @Query("""
            SELECT h FROM ChatHinweis h
            WHERE h.gueltigVon <= :tag AND h.gueltigBis >= :tag
            ORDER BY h.gueltigVon, h.id
            """)
    List<ChatHinweis> gueltigAm(LocalDate tag);

    /** Fuer die Pflegeseite: laufende und kommende zuerst, abgelaufene am Ende. */
    @Query("""
            SELECT h FROM ChatHinweis h
            ORDER BY CASE WHEN h.gueltigBis < :heute THEN 1 ELSE 0 END, h.gueltigVon, h.id
            """)
    List<ChatHinweis> alleFuerPflege(LocalDate heute);
}
