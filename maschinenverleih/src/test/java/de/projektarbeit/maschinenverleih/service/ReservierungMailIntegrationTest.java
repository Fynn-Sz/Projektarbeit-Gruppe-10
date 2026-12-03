package de.projektarbeit.maschinenverleih.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.model.Anrede;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.service.mail.ReservierungsMailEvent;

/**
 * Prueft, dass Reservieren und Stornieren das Mail-Event mit den richtigen Daten ausloesen.
 * Echte Datenbank (in der CI: Wegwerf-PostgreSQL), aber KEINE echte Mail:
 * {@code @Transactional} rollt am Testende zurueck - der Listener (AFTER_COMMIT) laeuft deshalb nie,
 * und ohne MAIL_PASSWORD wuerde der MailService ohnehin nichts verschicken.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class ReservierungMailIntegrationTest {

    // Weit in der Zukunft, damit keine echte Reservierung im Weg ist
    private static final LocalDate VON = LocalDate.now().plusYears(5);
    private static final LocalDate BIS = VON.plusDays(2);

    @Autowired
    private ReservierungService reservierungService;

    @Autowired
    private KundeService kundeService;

    @Autowired
    private MaschineService maschineService;

    @Autowired
    private KategorieService kategorieService;

    @Autowired
    private StandortService standortService;

    @Autowired
    private ApplicationEvents events;

    private Long kunde(String kundennummer, String email) {
        return kundeService.anlegen(new KundeRequest(kundennummer, Kundentyp.PRIVAT, null, Anrede.FRAU, "Birgit",
                "Mailtest", email, "0176 1234567", "Parkstr. 28", "42855", "Remscheid", null, null, null)).id();
    }

    private Long maschine() {
        return maschineService.anlegen(new MaschineRequest("M-MAILTEST", "Testbagger Mail", kategorieService.alle().getFirst().id(),
                standortService.alle().getFirst().id(), "Testwerk", 2022, 100, 500, new BigDecimal("50.00"), null,
                MaschinenStatus.VERFUEGBAR)).id();
    }

    private long anzahlMailEvents() {
        return events.stream(ReservierungsMailEvent.class).count();
    }

    @Test
    void reservierenLoestBestaetigungsmailMitAllenDatenAus() {
        var reservierung = reservierungService.reservieren(
                new ReservierungRequest(kunde("K-9901", "birgit@mailtest.example"), maschine(), VON, BIS));

        assertThat(events.stream(ReservierungsMailEvent.class)).singleElement().satisfies(e -> {
            assertThat(e.typ()).isEqualTo(ReservierungsMailEvent.Typ.BESTAETIGT);
            assertThat(e.reservierungId()).isEqualTo(reservierung.id());
            assertThat(e.empfaengerEmail()).isEqualTo("birgit@mailtest.example");
            assertThat(e.briefanrede()).isEqualTo("Sehr geehrte Frau Mailtest");
            assertThat(e.kundennummer()).isEqualTo("K-9901");
            assertThat(e.maschinenBezeichnung()).isEqualTo("Testbagger Mail");
            assertThat(e.inventarnummer()).isEqualTo("M-MAILTEST");
            assertThat(e.standortName()).isNotBlank();
            assertThat(e.von()).isEqualTo(VON);
            assertThat(e.bis()).isEqualTo(BIS);
            assertThat(e.mietTage()).isEqualTo(3);
            assertThat(e.voraussichtlicherPreis()).isEqualByComparingTo("150.00");
        });
    }

    @Test
    void abgelehnteDoppelbuchungLoestKeineMailAus() {
        Long maschineId = maschine();
        reservierungService.reservieren(new ReservierungRequest(kunde("K-9901", "birgit@mailtest.example"), maschineId, VON, BIS));
        Long zweiterKunde = kunde("K-9902", "zweite@mailtest.example");

        assertThatThrownBy(() -> reservierungService.reservieren(
                new ReservierungRequest(zweiterKunde, maschineId, VON.plusDays(1), BIS.plusDays(1))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(anzahlMailEvents()).isEqualTo(1); // nur die erste, erfolgreiche Reservierung
    }

    @Test
    void stornierenLoestStornierungsmailAus() {
        var reservierung = reservierungService.reservieren(
                new ReservierungRequest(kunde("K-9901", "birgit@mailtest.example"), maschine(), VON, BIS));

        reservierungService.stornieren(reservierung.id());

        assertThat(events.stream(ReservierungsMailEvent.class).map(ReservierungsMailEvent::typ))
                .containsExactly(ReservierungsMailEvent.Typ.BESTAETIGT, ReservierungsMailEvent.Typ.STORNIERT);
    }

    @Test
    void altkundeOhneEmailKannTrotzdemReservieren() {
        var reservierung = reservierungService.reservieren(
                new ReservierungRequest(kunde("K-9903", null), maschine(), VON, BIS));

        assertThat(reservierung.id()).isNotNull();
        assertThat(events.stream(ReservierungsMailEvent.class)).singleElement()
                .satisfies(e -> assertThat(e.empfaengerEmail()).isNull());
    }
}
