package de.projektarbeit.maschinenverleih.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;

public interface BenutzerRepository extends JpaRepository<Benutzer, Long> {

    Optional<Benutzer> findByBenutzernameIgnoreCase(String benutzername);

    boolean existsByBenutzernameIgnoreCase(String benutzername);

    boolean existsByRolle(Rolle rolle);
}
