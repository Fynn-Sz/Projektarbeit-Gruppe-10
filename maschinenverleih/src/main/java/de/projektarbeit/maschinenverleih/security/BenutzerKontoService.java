package de.projektarbeit.maschinenverleih.security;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/** Eigenes Konto: Passwort ändern. */
@Service
public class BenutzerKontoService {

    /** Ein Fehler, der einem Formularfeld zugeordnet ist. */
    public record Fehler(String feld, String meldung) {
    }

    private final BenutzerRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public BenutzerKontoService(BenutzerRepository repository, PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    /**
     * Prueft die Eingaben und speichert bei Erfolg den neuen BCrypt-Hash.
     *
     * @return leere Liste = Passwort geaendert, sonst die Fehler je Feld
     */
    @Transactional
    public List<Fehler> aenderePasswort(Long benutzerId, String altesPasswort, String neuesPasswort,
            String neuesPasswortWiederholung) {
        var benutzer = repository.findById(benutzerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Benutzerkonto nicht gefunden"));
        List<Fehler> fehler = new ArrayList<>();

        boolean altesRichtig = false;
        if (leer(altesPasswort)) {
            fehler.add(new Fehler("altesPasswort", "Bitte geben Sie Ihr aktuelles Passwort ein."));
        } else if (!passwordEncoder.matches(altesPasswort, benutzer.getPasswortHash())) {
            fehler.add(new Fehler("altesPasswort", "Das aktuelle Passwort ist falsch."));
        } else {
            altesRichtig = true;
        }

        if (leer(neuesPasswort)) {
            fehler.add(new Fehler("neuesPasswort", "Bitte geben Sie ein neues Passwort ein."));
        } else if (neuesPasswort.length() < AdminStartKonfiguration.MIN_PASSWORT_LAENGE) {
            fehler.add(new Fehler("neuesPasswort", "Das neue Passwort muss mindestens "
                    + AdminStartKonfiguration.MIN_PASSWORT_LAENGE + " Zeichen lang sein."));
        } else if (neuesPasswort.getBytes(StandardCharsets.UTF_8).length > AdminStartKonfiguration.MAX_PASSWORT_BYTES) {
            fehler.add(new Fehler("neuesPasswort", "Das neue Passwort darf höchstens "
                    + AdminStartKonfiguration.MAX_PASSWORT_BYTES + " Zeichen lang sein (Umlaute zählen doppelt)."));
        } else if (altesRichtig && neuesPasswort.equals(altesPasswort)) {
            fehler.add(new Fehler("neuesPasswort", "Das neue Passwort muss sich vom bisherigen unterscheiden."));
        }

        if (!leer(neuesPasswort) && !Objects.equals(neuesPasswort, neuesPasswortWiederholung)) {
            fehler.add(new Fehler("neuesPasswortWiederholung",
                    "Die Wiederholung stimmt nicht mit dem neuen Passwort überein."));
        }

        if (!fehler.isEmpty()) {
            return fehler;
        }
        benutzer.aenderePasswortHash(passwordEncoder.encode(neuesPasswort), LocalDateTime.now());
        repository.save(benutzer);
        auditService.protokolliereSicherheitsereignis(benutzer.getBenutzername(), AuditAktion.PASSWORT_GEAENDERT,
                "benutzer", benutzer.getId(), "Passwort vom Benutzer selbst geändert");
        return List.of();
    }

    private static boolean leer(String text) {
        return text == null || text.isEmpty();
    }
}
