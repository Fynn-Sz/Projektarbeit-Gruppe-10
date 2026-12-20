package de.projektarbeit.maschinenverleih.model;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.API_NUTZEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.BENUTZER_VERWALTEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.CHAT_PFLEGEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.EIGENE_KUNDENDATEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.HISTORIE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

/**
 * Die Rechte-Matrix als Tabelle: Welche Rolle hat welche Berechtigung? Aendert jemand das Enum Rolle,
 * faellt hier sofort auf, wenn eine Rolle zu viel (oder zu wenig) darf.
 */
class RolleTest {

    @Test
    void administratorHatAlleMitarbeiterrechteAberKeineKundenrechte() {
        var erwartet = EnumSet.allOf(Berechtigung.class);
        erwartet.removeAll(Rolle.KUNDE.getBerechtigungen());
        assertThat(Rolle.ADMINISTRATOR.getBerechtigungen()).isEqualTo(erwartet);
        // Sonst wuerde ZugriffsPruefung den Administrator auch als Kunden behandeln
        assertThat(Rolle.ADMINISTRATOR.getBerechtigungen())
                .doesNotContain(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN, TICKETS_EIGENE);
    }

    @Test
    void mitarbeiterrolleUndKundenrechteSchliessenSichAus() {
        for (Rolle rolle : Rolle.values()) {
            boolean mitarbeiter = rolle.hat(RESERVIERUNGEN_ALLE_LESEN) || rolle.hat(TICKETS_ALLE_LESEN);
            boolean kunde = rolle.hat(RESERVIERUNGEN_EIGENE) || rolle.hat(EIGENE_KUNDENDATEN)
                    || rolle.hat(TICKETS_EIGENE);
            assertThat(mitarbeiter && kunde).as(rolle.name()).isFalse();
            assertThat(rolle.brauchtKunde()).as(rolle.name()).isEqualTo(kunde);
        }
    }

    @Test
    void sachbearbeitungMachtDasTagesgeschaeftOhneBenutzerApiUndAbrechnung() {
        assertThat(Rolle.SACHBEARBEITUNG.getBerechtigungen()).containsExactlyInAnyOrder(
                STAMMDATEN_LESEN, STAMMDATEN_BEARBEITEN, HISTORIE_LESEN,
                RESERVIERUNGEN_ALLE_LESEN, RESERVIERUNGEN_ALLE_BEARBEITEN, RESERVIERUNGEN_FREIGEBEN, CHAT_PFLEGEN,
                TICKETS_ALLE_LESEN, TICKETS_ALLE_BEARBEITEN);
    }

    @Test
    void ticketsSehenUndBearbeitenAlleNurAdministratorUndSachbearbeitung() {
        assertThat(Arrays.stream(Rolle.values()).filter(r -> r.hat(TICKETS_ALLE_LESEN)))
                .containsExactly(Rolle.ADMINISTRATOR, Rolle.SACHBEARBEITUNG);
        assertThat(Arrays.stream(Rolle.values()).filter(r -> r.hat(TICKETS_ALLE_BEARBEITEN)))
                .containsExactly(Rolle.ADMINISTRATOR, Rolle.SACHBEARBEITUNG);
    }

    @Test
    void denHilfeAssistentenPflegenNurAdministratorUndSachbearbeitung() {
        assertThat(Arrays.stream(Rolle.values()).filter(r -> r.hat(CHAT_PFLEGEN)))
                .containsExactly(Rolle.ADMINISTRATOR, Rolle.SACHBEARBEITUNG);
    }

    @Test
    void kundenanfragenGebenNurAdministratorUndSachbearbeitungFrei() {
        assertThat(Arrays.stream(Rolle.values()).filter(r -> r.hat(RESERVIERUNGEN_FREIGEBEN)))
                .containsExactly(Rolle.ADMINISTRATOR, Rolle.SACHBEARBEITUNG);
    }

    @Test
    void buchhaltungLiestNurUndExportiertDieAbrechnung() {
        assertThat(Rolle.BUCHHALTUNG.getBerechtigungen()).containsExactlyInAnyOrder(
                STAMMDATEN_LESEN, RESERVIERUNGEN_ALLE_LESEN, ABRECHNUNG_EXPORTIEREN);
        // keine einzige aendernde Berechtigung, keine Tickets und kein Audit-Trail (Wunsch der Fachseite)
        assertThat(Rolle.BUCHHALTUNG.getBerechtigungen()).doesNotContain(STAMMDATEN_BEARBEITEN,
                RESERVIERUNGEN_ALLE_BEARBEITEN, RESERVIERUNGEN_FREIGEBEN, BENUTZER_VERWALTEN, HISTORIE_LESEN, API_NUTZEN,
                TICKETS_ALLE_LESEN, TICKETS_ALLE_BEARBEITEN, TICKETS_EIGENE);
    }

    @Test
    void kundeSiehtNurEigeneDaten() {
        assertThat(Rolle.KUNDE.getBerechtigungen())
                .containsExactlyInAnyOrder(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN, TICKETS_EIGENE);
    }

    @Test
    void nurDerAdministratorVerwaltetBenutzerUndNutztDieApi() {
        for (Berechtigung nurAdmin : EnumSet.of(BENUTZER_VERWALTEN, API_NUTZEN)) {
            assertThat(Arrays.stream(Rolle.values()).filter(r -> r.hat(nurAdmin)))
                    .as(nurAdmin.name()).containsExactly(Rolle.ADMINISTRATOR);
        }
    }

    @Test
    void nurKundenkontenBrauchenEinenKunden() {
        assertThat(Arrays.stream(Rolle.values()).filter(Rolle::brauchtKunde)).containsExactly(Rolle.KUNDE);
    }

    @Test
    void jedeRolleHatEineBeschreibungFuerDasFormular() {
        for (Rolle rolle : Rolle.values()) {
            assertThat(rolle.getBezeichnung()).isNotBlank();
            assertThat(rolle.getBeschreibung()).isNotBlank();
        }
    }
}
