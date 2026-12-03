package de.projektarbeit.maschinenverleih.service.mail;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import de.projektarbeit.maschinenverleih.config.MailEigenschaften;
import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Verschickt Reservierungs- und Stornierungsbestaetigungen per SMTP (US 1 / US 13).
 *
 * Jede Mail hat einen Text- UND einen HTML-Teil (multipart/alternative): Spamfilter werten reine
 * HTML-Mails ab, und jeder Mail-Client - auch ein Screenreader oder reiner Text-Client - kann sie lesen.
 *
 * Wichtig: Diese Klasse wirft nie eine Exception nach aussen. Die Reservierung ist zu diesem Zeitpunkt
 * schon gespeichert und bleibt gueltig - auch wenn die Mail nicht rausgeht (fehlende Adresse,
 * Versand abgeschaltet, Mailserver nicht erreichbar). Das steht dann im Log.
 */
@Service
public class MailService {

    private static final Logger LOG = LoggerFactory.getLogger(MailService.class);

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMANY);

    private final JavaMailSender mailSender;
    private final ITemplateEngine templateEngine;
    private final MailEigenschaften eigenschaften;
    private final String smtpPasswort;
    private final boolean smtpAuth;

    public MailService(JavaMailSender mailSender, ITemplateEngine templateEngine, MailEigenschaften eigenschaften,
            @Value("${spring.mail.password:}") String smtpPasswort,
            @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean smtpAuth) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.eigenschaften = eigenschaften;
        this.smtpPasswort = smtpPasswort == null ? "" : smtpPasswort;
        this.smtpAuth = smtpAuth;
    }

    /** Beim Start einmal ins Log schreiben, ob Mails verschickt werden - so faellt ein fehlendes Passwort sofort auf. */
    @PostConstruct
    void pruefeKonfiguration() {
        if (!eigenschaften.aktiv()) {
            LOG.info("E-Mail-Versand ist deaktiviert (MAIL_ENABLED=false).");
        } else if (fehltPasswort()) {
            LOG.warn("E-Mail-Versand ist konfiguriert, aber MAIL_PASSWORD ist leer - "
                    + "Mails werden bis zur Hinterlegung des Passworts uebersprungen.");
        } else {
            LOG.info("E-Mail-Versand ist aktiv (Absender {}).", eigenschaften.absender());
        }
    }

    /** true, wenn Mails tatsaechlich verschickt werden (Versand eingeschaltet und Passwort hinterlegt). */
    public boolean istVersandBereit() {
        return eigenschaften.aktiv() && !fehltPasswort();
    }

    public void sendeReservierungsMail(ReservierungsMailEvent event) {
        if (event.empfaengerEmail() == null || event.empfaengerEmail().isBlank()) {
            LOG.info("Keine E-Mail-Adresse bei Kunde {} hinterlegt - Versand fuer Reservierung #{} uebersprungen.",
                    event.kundennummer(), event.reservierungId());
            return;
        }
        if (!istVersandBereit()) {
            LOG.info("E-Mail-Versand nicht eingerichtet (deaktiviert oder MAIL_PASSWORD leer) - "
                    + "Mail fuer Reservierung #{} uebersprungen.", event.reservierungId());
            return;
        }
        try {
            mailSender.send(baueNachricht(event));
            LOG.info("E-Mail ({}) fuer Reservierung #{} an {} versendet.",
                    event.typ(), event.reservierungId(), maskiere(event.empfaengerEmail()));
        } catch (MessagingException | UnsupportedEncodingException | RuntimeException e) {
            // RuntimeException deckt Springs MailException (Server nicht erreichbar, Anmeldung falsch ...) ab
            LOG.error("Fehler beim E-Mail-Versand fuer Reservierung #{} an {}: {}",
                    event.reservierungId(), maskiere(event.empfaengerEmail()), e.getMessage());
        }
    }

    private MimeMessage baueNachricht(ReservierungsMailEvent event)
            throws MessagingException, UnsupportedEncodingException {
        boolean storniert = event.typ() == ReservierungsMailEvent.Typ.STORNIERT;

        var nachricht = mailSender.createMimeMessage();
        var helper = new MimeMessageHelper(nachricht, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                StandardCharsets.UTF_8.name());
        helper.setFrom(eigenschaften.absender(), eigenschaften.absenderName());
        helper.setTo(event.empfaengerEmail());
        helper.setSubject((storniert ? "Stornierungsbestätigung #" : "Reservierungsbestätigung #")
                + event.reservierungId() + " – " + event.maschinenBezeichnung());
        helper.setText(textTeil(event, storniert), htmlTeil(event, storniert));
        return nachricht;
    }

    private String htmlTeil(ReservierungsMailEvent event, boolean storniert) {
        var kontext = new Context(Locale.GERMANY);
        kontext.setVariable("event", event);
        kontext.setVariable("von", datum(event.von()));
        kontext.setVariable("bis", datum(event.bis()));
        kontext.setVariable("tagesmietpreis", euro(event.tagesmietpreis()));
        kontext.setVariable("gesamtpreis", euro(event.voraussichtlicherPreis()));
        kontext.setVariable("absenderName", eigenschaften.absenderName());
        return templateEngine.process(storniert ? "mail/reservierung-stornierung" : "mail/reservierung-bestaetigung",
                kontext);
    }

    private String textTeil(ReservierungsMailEvent event, boolean storniert) {
        var text = new StringBuilder();
        text.append(event.briefanrede()).append(",\n\n");
        if (storniert) {
            text.append("Ihre Reservierung #").append(event.reservierungId())
                    .append(" wurde verbindlich storniert. Die Maschine ist für den Zeitraum wieder freigegeben.\n\n");
        } else {
            text.append("vielen Dank für Ihre Reservierung. Die Maschine ist verbindlich für Sie reserviert.\n\n");
        }
        text.append("Reservierungsnummer: #").append(event.reservierungId()).append('\n');
        if (event.kundennummer() != null) {
            text.append("Kundennummer: ").append(event.kundennummer()).append('\n');
        }
        text.append("Maschine: ").append(event.maschinenBezeichnung())
                .append(" (Inventarnummer ").append(event.inventarnummer()).append(")\n");
        text.append("Abholung: Standort ").append(event.standortName());
        if (event.standortAdresse() != null) {
            text.append(", ").append(event.standortAdresse());
        }
        text.append('\n');
        text.append(storniert ? "Ursprünglicher Zeitraum: " : "Zeitraum: ")
                .append(datum(event.von())).append(" – ").append(datum(event.bis()))
                .append(" (").append(event.mietTage()).append(event.mietTage() == 1 ? " Miettag)\n" : " Miettage)\n");
        if (!storniert) {
            text.append("Tagesmietpreis: ").append(euro(event.tagesmietpreis())).append('\n');
            text.append("Voraussichtlicher Preis: ").append(euro(event.voraussichtlicherPreis())).append('\n');
            text.append("\nBitte geben Sie bei Rückfragen Ihre Reservierungsnummer an.\n");
        } else {
            text.append("\nFalls Sie die Maschine doch benötigen, können Sie jederzeit eine neue Reservierung vornehmen.\n");
        }
        text.append("\nMit freundlichen Grüßen\n").append(eigenschaften.absenderName()).append('\n');
        return text.toString();
    }

    private boolean fehltPasswort() {
        return smtpAuth && smtpPasswort.isBlank();
    }

    /** 01.12.2026 - wie auf der Weboberflaeche */
    static String datum(LocalDate datum) {
        return datum == null ? "" : DATUM.format(datum);
    }

    /** 1.234,50 € - wie auf der Weboberflaeche (normales Leerzeichen vor dem Euro-Zeichen) */
    static String euro(BigDecimal betrag) {
        if (betrag == null) {
            return "";
        }
        // DecimalFormat ist nicht threadsicher -> pro Aufruf neu (der Versand laeuft in mehreren Threads)
        var format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        return format.format(betrag) + " €";
    }

    /** Datensparsam loggen (DSGVO): "m***@mustermann-bau.de" statt der vollen Adresse. */
    static String maskiere(String email) {
        int at = email.indexOf('@');
        return at <= 0 ? "***" : email.charAt(0) + "***" + email.substring(at);
    }
}
