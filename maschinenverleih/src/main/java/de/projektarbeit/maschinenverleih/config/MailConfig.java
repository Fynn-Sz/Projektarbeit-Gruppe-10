package de.projektarbeit.maschinenverleih.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Schaltet den E-Mail-Versand im Hintergrund ein.
 * {@code @EnableAsync}: Methoden mit {@code @Async} laufen in einem eigenen Thread - die Reservierung
 * muss so nicht auf den Mailserver warten (siehe ReservierungsMailListener).
 */
@Configuration
@EnableAsync
@EnableConfigurationProperties(MailEigenschaften.class)
public class MailConfig {
}
