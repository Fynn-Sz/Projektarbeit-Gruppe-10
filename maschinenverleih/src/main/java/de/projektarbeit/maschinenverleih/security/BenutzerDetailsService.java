package de.projektarbeit.maschinenverleih.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;

/** Laedt ein Benutzerkonto fuer die Anmeldung (Gross-/Kleinschreibung des Namens egal). */
@Service
public class BenutzerDetailsService implements UserDetailsService {

    private final BenutzerRepository repository;

    public BenutzerDetailsService(BenutzerRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        String name = username == null ? "" : username.trim();
        return repository.findByBenutzernameIgnoreCase(name)
                .map(AngemeldeterBenutzer::von)
                // Der Text erscheint nie in der Oberflaeche (dort steht immer dieselbe Meldung)
                .orElseThrow(() -> new UsernameNotFoundException("Benutzer nicht gefunden"));
    }
}
