package de.projektarbeit.maschinenverleih.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Fachliche Mail-Einstellungen aus application.properties ("app.mail.*").
 * Die SMTP-Zugangsdaten selbst stehen unter "spring.mail.*" und kommen aus Umgebungsvariablen.
 *
 * @param aktiv        Schalter fuer den Versand (MAIL_ENABLED), z. B. in der CI auf false
 * @param absender     Absenderadresse der E-Mails (MAIL_FROM)
 * @param absenderName Anzeigename des Absenders (MAIL_FROM_NAME)
 */
@ConfigurationProperties(prefix = "app.mail")
public record MailEigenschaften(
        boolean aktiv,
        String absender,
        String absenderName) {
}
