package de.projektarbeit.maschinenverleih.security;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureDisabledEvent;
import org.springframework.security.authentication.event.AuthenticationFailureLockedEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/**
 * Zaehlt Fehlversuche und sperrt ein Konto nach 5 Fehlversuchen fuer 15 Minuten.
 * Reagiert auf die Ereignisse, die Spring Security bei jeder Anmeldung veroeffentlicht.
 * Eigene Transaktion je Ereignis (REQUIRES_NEW): Zaehler und Audit-Eintrag werden gespeichert,
 * obwohl die Anmeldung selbst fehlschlaegt.
 */
@Service
public class AnmeldeversuchService {

    public static final int MAX_FEHLVERSUCHE = 5;
    public static final int SPERRDAUER_MINUTEN = 15;

    private static final String TABELLE = "benutzer";
    private static final Logger LOG = LoggerFactory.getLogger(AnmeldeversuchService.class);

    private final BenutzerRepository repository;
    private final AuditService auditService;

    public AnmeldeversuchService(BenutzerRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    /** Falsches Passwort oder unbekannter Benutzername (beides sieht fuer Spring gleich aus). */
    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fehlversuch(AuthenticationFailureBadCredentialsEvent ereignis) {
        String eingabe = eingegebenerName(ereignis);
        LocalDateTime jetzt = LocalDateTime.now();
        var gefunden = repository.findByBenutzernameIgnoreCase(eingabe);
        if (gefunden.isEmpty()) {
            auditService.protokolliereSicherheitsereignis(eingabe, AuditAktion.ANMELDUNG_FEHLGESCHLAGEN, TABELLE,
                    null, "Unbekannter Benutzername");
            return;
        }
        var benutzer = gefunden.get();
        if (benutzer.sperreAbgelaufen(jetzt)) {
            // Nach einer abgelaufenen Sperre beginnt die Zaehlung von vorn
            benutzer.setFehlversuche(0);
            benutzer.setGesperrtBis(null);
        }
        benutzer.setFehlversuche(benutzer.getFehlversuche() + 1);
        auditService.protokolliereSicherheitsereignis(benutzer.getBenutzername(), AuditAktion.ANMELDUNG_FEHLGESCHLAGEN,
                TABELLE, benutzer.getId(), "Fehlversuch " + benutzer.getFehlversuche() + " von " + MAX_FEHLVERSUCHE);
        if (benutzer.getFehlversuche() >= MAX_FEHLVERSUCHE) {
            benutzer.setGesperrtBis(jetzt.plusMinutes(SPERRDAUER_MINUTEN));
            auditService.protokolliereSicherheitsereignis(benutzer.getBenutzername(), AuditAktion.KONTO_GESPERRT,
                    TABELLE, benutzer.getId(),
                    "Konto für " + SPERRDAUER_MINUTEN + " Minuten gesperrt bis " + benutzer.getGesperrtBis());
            LOG.warn("Benutzerkonto #{} nach {} Fehlversuchen fuer {} Minuten gesperrt",
                    benutzer.getId(), MAX_FEHLVERSUCHE, SPERRDAUER_MINUTEN);
        }
        repository.save(benutzer);
    }

    /** Anmeldeversuch waehrend einer Sperre: protokollieren, Sperre aber nicht verlaengern. */
    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void gesperrt(AuthenticationFailureLockedEvent ereignis) {
        protokolliereMitKonto(ereignis, "Anmeldeversuch während aktiver Kontosperre");
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deaktiviert(AuthenticationFailureDisabledEvent ereignis) {
        protokolliereMitKonto(ereignis, "Anmeldeversuch mit deaktiviertem Konto");
    }

    /** Erfolgreiche Anmeldung: Zaehler und Sperre zuruecksetzen, Zeitpunkt merken. */
    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void erfolg(AuthenticationSuccessEvent ereignis) {
        if (!(ereignis.getAuthentication().getPrincipal() instanceof AngemeldeterBenutzer angemeldet)) {
            return;
        }
        repository.findById(angemeldet.getId()).ifPresent(benutzer -> {
            benutzer.setFehlversuche(0);
            benutzer.setGesperrtBis(null);
            benutzer.setLetzteAnmeldung(LocalDateTime.now());
            repository.save(benutzer);
        });
    }

    private void protokolliereMitKonto(AbstractAuthenticationFailureEvent ereignis, String details) {
        String eingabe = eingegebenerName(ereignis);
        var benutzer = repository.findByBenutzernameIgnoreCase(eingabe);
        auditService.protokolliereSicherheitsereignis(
                benutzer.map(b -> b.getBenutzername()).orElse(eingabe), AuditAktion.ANMELDUNG_FEHLGESCHLAGEN, TABELLE,
                benutzer.map(b -> b.getId()).orElse(null), details);
    }

    private static String eingegebenerName(AbstractAuthenticationFailureEvent ereignis) {
        String name = ereignis.getAuthentication().getName();
        return name == null ? "" : name.trim();
    }
}
