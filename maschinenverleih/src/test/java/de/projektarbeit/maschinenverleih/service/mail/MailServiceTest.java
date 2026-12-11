package de.projektarbeit.maschinenverleih.service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import de.projektarbeit.maschinenverleih.config.MailEigenschaften;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

/**
 * Unit-Test ohne Datenbank und ohne Mailserver: Der JavaMailSender ist ein Mockito-Mock,
 * die Mail-Vorlagen werden mit einer echten Thymeleaf-Engine aus src/main/resources/templates erzeugt.
 */
class MailServiceTest {

    private static final MailEigenschaften AKTIV =
            new MailEigenschaften(true, "info.gruppe10@bbk-it-10.de", "Maschinenverleih Gruppe 10");

    private JavaMailSender mailSender;

    @BeforeEach
    void vorbereiten() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(aufruf -> new MimeMessage((Session) null));
    }

    private MailService service(MailEigenschaften eigenschaften, String passwort, boolean smtpAuth) {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return new MailService(mailSender, engine, eigenschaften, passwort, smtpAuth);
    }

    private static ReservierungsMailEvent event(ReservierungsMailEvent.Typ typ, String email) {
        return new ReservierungsMailEvent(typ, 42L, email, "Sehr geehrte Frau Krause", "Testbau Krause GmbH (Birgit Krause)",
                "K-1001", "Minibagger CAT 301.7", "M-0001", "Bielefeld", "Industriestrasse 12, 33602 Bielefeld",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), 5,
                new BigDecimal("89.00"), new BigDecimal("445.00"), LocalDateTime.of(2026, 11, 26, 10, 15),
                typ == ReservierungsMailEvent.Typ.ABGELEHNT ? "Die Maschine ist an diesen Tagen zur Wartung eingeplant." : null);
    }

    private MimeMessage versendeteNachricht() throws Exception {
        var captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        var nachricht = captor.getValue();
        nachricht.saveChanges(); // setzt die Kopfzeilen (Content-Type ...) wie beim echten Versand
        return nachricht;
    }

    /** Sammelt alle Textteile (text/plain und text/html) einer verschachtelten Multipart-Mail ein. */
    private static List<String> textteile(Part teil) throws Exception {
        var ergebnis = new ArrayList<String>();
        if (teil.getContent() instanceof MimeMultipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                ergebnis.addAll(textteile(multipart.getBodyPart(i)));
            }
        } else if (teil.isMimeType("text/*")) {
            ergebnis.add((String) teil.getContent());
        }
        return ergebnis;
    }

    @Test
    void bestaetigungsmailEnthaeltAlleAngabenInTextUndHtml() throws Exception {
        service(AKTIV, "geheim", true).sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "krause@example.de"));

        var nachricht = versendeteNachricht();
        assertThat(nachricht.getAllRecipients()).extracting(a -> ((InternetAddress) a).getAddress())
                .containsExactly("krause@example.de");
        var absender = (InternetAddress) nachricht.getFrom()[0];
        assertThat(absender.getAddress()).isEqualTo("info.gruppe10@bbk-it-10.de");
        assertThat(absender.getPersonal()).isEqualTo("Maschinenverleih Gruppe 10");
        assertThat(nachricht.getSubject()).isEqualTo("Reservierungsbestätigung #42 – Minibagger CAT 301.7");

        var teile = textteile(nachricht);
        assertThat(teile).hasSize(2); // Text UND HTML
        assertThat(teile.get(0)).doesNotContain("<html");
        assertThat(teile.get(1)).contains("<html");
        for (String teil : teile) {
            assertThat(teil)
                    .contains("Sehr geehrte Frau Krause,")
                    .contains("#42")
                    .contains("Minibagger CAT 301.7")
                    .contains("M-0001")
                    .contains("Industriestrasse 12, 33602 Bielefeld")
                    .contains("01.12.2026")
                    .contains("05.12.2026")
                    .contains("5 Miettage")
                    .contains("89,00 €")
                    .contains("445,00 €");
        }
    }

    @Test
    void stornierungsmailHatEigenenBetreffUndKeinenPreis() throws Exception {
        service(AKTIV, "geheim", true).sendeReservierungsMail(event(ReservierungsMailEvent.Typ.STORNIERT, "krause@example.de"));

        var nachricht = versendeteNachricht();
        assertThat(nachricht.getSubject()).isEqualTo("Stornierungsbestätigung #42 – Minibagger CAT 301.7");
        for (String teil : textteile(nachricht)) {
            assertThat(teil)
                    .contains("Sehr geehrte Frau Krause,")
                    .contains("storniert")
                    .contains("Ursprünglicher Zeitraum")
                    .contains("01.12.2026")
                    .doesNotContain("445,00 €");
        }
    }

    @Test
    void kundeOhneEmailWirdUebersprungen() {
        var service = service(AKTIV, "geheim", true);

        assertThatCode(() -> {
            service.sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, null));
            service.sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, ""));
            service.sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "   "));
        }).doesNotThrowAnyException();
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void ohnePasswortOderAbgeschaltetWirdNichtVersendet() {
        var abgeschaltet = new MailEigenschaften(false, AKTIV.absender(), AKTIV.absenderName());

        service(abgeschaltet, "geheim", true).sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "krause@example.de"));
        service(AKTIV, "", true).sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "krause@example.de"));

        verify(mailSender, never()).send(any(MimeMessage.class));
        assertThat(service(abgeschaltet, "geheim", true).istVersandBereit()).isFalse();
        assertThat(service(AKTIV, "", true).istVersandBereit()).isFalse();
        assertThat(service(AKTIV, "geheim", true).istVersandBereit()).isTrue();
    }

    @Test
    void ohneSmtpAnmeldungReichtEinLeeresPasswort() {
        // z. B. ein lokaler Test-Mailserver, der keine Anmeldung verlangt
        var service = service(AKTIV, "", false);

        service.sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "krause@example.de"));

        assertThat(service.istVersandBereit()).isTrue();
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void fehlerDesMailserversWirdAbgefangen() {
        doThrow(new MailSendException("Connection refused: mail.bbk-it-10.de:587"))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatCode(() -> service(AKTIV, "geheim", true)
                .sendeReservierungsMail(event(ReservierungsMailEvent.Typ.BESTAETIGT, "krause@example.de")))
                .doesNotThrowAnyException();
    }

    @Test
    void formatiertBetraegeDatumUndAdresseWieDieWeboberflaeche() {
        assertThat(MailService.euro(new BigDecimal("1234.5"))).isEqualTo("1.234,50 €");
        assertThat(MailService.datum(LocalDate.of(2026, 1, 5))).isEqualTo("05.01.2026");
        assertThat(MailService.maskiere("max@mustermann-bau.de")).isEqualTo("m***@mustermann-bau.de");
    }
}
