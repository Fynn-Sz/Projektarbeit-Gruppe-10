package de.projektarbeit.maschinenverleih.service.mail;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Verschickt die Mail erst, wenn die Reservierung bzw. Stornierung wirklich gespeichert ist.
 *
 * AFTER_COMMIT: Wird die Transaktion zurueckgerollt (z. B. Doppelbuchung -> 409), gibt es auch keine Mail.
 * Ausserdem ist die Zeilensperre der Maschine (SELECT ... FOR UPDATE) dann schon wieder frei.
 * {@code @Async}: Der Versand laeuft in einem eigenen Thread - ein langsamer oder ausgefallener
 * Mailserver verzoegert die Bestaetigungsseite nicht.
 */
@Component
public class ReservierungsMailListener {

    private final MailService mailService;

    public ReservierungsMailListener(MailService mailService) {
        this.mailService = mailService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void nachCommit(ReservierungsMailEvent event) {
        mailService.sendeReservierungsMail(event);
    }
}
