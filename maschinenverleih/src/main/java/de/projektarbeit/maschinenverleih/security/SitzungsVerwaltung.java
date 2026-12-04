package de.projektarbeit.maschinenverleih.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Beendet alle Sitzungen eines Benutzers sofort - z. B. nach Deaktivierung oder Rollenwechsel.
 * Spring Security fuehrt jede Sitzung im SessionRegistry (siehe SecurityConfig). Eine beendete Sitzung
 * wird bei der naechsten Anfrage abgemeldet und auf /anmelden?abgelaufen umgeleitet - entzogene Rechte
 * greifen damit ohne Verzoegerung.
 */
@Component
public class SitzungsVerwaltung {

    private static final Logger LOG = LoggerFactory.getLogger(SitzungsVerwaltung.class);

    private final SessionRegistry sessionRegistry;

    public SitzungsVerwaltung(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    /**
     * Sofort beenden - und, falls eine Transaktion laeuft, nach dem Commit noch einmal: So trifft es auch
     * eine Sitzung, die sich genau dazwischen mit dem alten Stand angemeldet hat.
     */
    public void beendeAlleSitzungen(Long benutzerId) {
        beende(benutzerId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    beende(benutzerId);
                }
            });
        }
    }

    private void beende(Long benutzerId) {
        int anzahl = 0;
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof AngemeldeterBenutzer benutzer && benutzerId.equals(benutzer.getId())) {
                for (SessionInformation sitzung : sessionRegistry.getAllSessions(principal, false)) {
                    sitzung.expireNow();
                    anzahl++;
                }
            }
        }
        if (anzahl > 0) {
            LOG.info("{} Sitzung(en) von Benutzerkonto #{} beendet", anzahl, benutzerId);
        }
    }
}
