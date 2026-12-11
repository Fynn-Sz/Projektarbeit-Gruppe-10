package de.projektarbeit.maschinenverleih.security;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/**
 * Legt beim Start einmalig das erste Administratorkonto an (ADMIN_USER / ADMIN_PASSWORD aus der .env).
 * Gibt es schon ein Administratorkonto oder den Namen, passiert nichts - ein spaeter geaendertes Passwort
 * wird also nie ueberschrieben.
 */
@Component
public class AdminStartKonfiguration implements ApplicationRunner {

    public static final int MIN_PASSWORT_LAENGE = 12;
    // BCrypt verarbeitet hoechstens 72 Byte
    public static final int MAX_PASSWORT_BYTES = 72;
    // Spalte benutzer.benutzername
    private static final int MAX_BENUTZERNAME_LAENGE = 50;

    private static final Logger LOG = LoggerFactory.getLogger(AdminStartKonfiguration.class);

    private final BenutzerRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final String adminBenutzer;
    private final String adminPasswort;

    public AdminStartKonfiguration(BenutzerRepository repository, PasswordEncoder passwordEncoder,
            AuditService auditService,
            @Value("${app.security.admin-benutzer:}") String adminBenutzer,
            @Value("${app.security.admin-passwort:}") String adminPasswort) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.adminBenutzer = adminBenutzer == null ? "" : adminBenutzer.trim();
        this.adminPasswort = adminPasswort == null ? "" : adminPasswort;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminBenutzer.isEmpty() && adminPasswort.isEmpty()) {
            LOG.warn("ADMIN_USER und ADMIN_PASSWORD sind nicht gesetzt - es wird kein Administratorkonto angelegt.");
            return;
        }
        if (adminBenutzer.isEmpty() || adminPasswort.isEmpty()) {
            throw new IllegalStateException("ADMIN_USER und ADMIN_PASSWORD muessen beide gesetzt sein (oder beide leer).");
        }
        if (adminBenutzer.length() > MAX_BENUTZERNAME_LAENGE) {
            throw new IllegalStateException("ADMIN_USER darf hoechstens " + MAX_BENUTZERNAME_LAENGE + " Zeichen lang sein.");
        }
        int bytes = adminPasswort.getBytes(StandardCharsets.UTF_8).length;
        if (adminPasswort.length() < MIN_PASSWORT_LAENGE || bytes > MAX_PASSWORT_BYTES) {
            throw new IllegalStateException("ADMIN_PASSWORD muss " + MIN_PASSWORT_LAENGE + " bis " + MAX_PASSWORT_BYTES
                    + " Zeichen lang sein (Umlaute zaehlen doppelt).");
        }
        if (repository.existsByRolle(Rolle.ADMINISTRATOR) || repository.existsByBenutzernameIgnoreCase(adminBenutzer)) {
            LOG.info("Administratorkonto ist bereits vorhanden - ADMIN_USER/ADMIN_PASSWORD werden nicht verwendet.");
            return;
        }
        var benutzer = repository.save(new Benutzer(adminBenutzer, passwordEncoder.encode(adminPasswort),
                Rolle.ADMINISTRATOR, null));
        // Benutzer.toString() enthaelt weder Passwort noch Hash
        auditService.protokolliere(AuditAktion.ANGELEGT, "benutzer", benutzer.getId(), null, benutzer);
        LOG.info("Erstes Administratorkonto #{} wurde angelegt.", benutzer.getId());
    }
}
