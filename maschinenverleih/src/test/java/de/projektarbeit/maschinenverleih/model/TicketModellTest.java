package de.projektarbeit.maschinenverleih.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import de.projektarbeit.maschinenverleih.dto.TicketNachrichtProtokoll;
import de.projektarbeit.maschinenverleih.dto.TicketNachrichtResponse;
import de.projektarbeit.maschinenverleih.dto.TicketProtokoll;
import de.projektarbeit.maschinenverleih.dto.TicketResponse;

/**
 * Fachliche Grundregeln des Ticketmodells (US 17): Berechnung der Prioritaet, Sichtbarkeit zwischen Kunde
 * und Mitarbeiter sowie Datenminimierung im Audit-Protokoll.
 */
class TicketModellTest {

    @ParameterizedTest
    @CsvSource({
            "STOERUNG,    false, true,  KRITISCH",
            "SCHADEN,     true,  true,  KRITISCH",
            "STOERUNG,    true,  false, HOCH",
            "REKLAMATION, true,  false, HOCH",
            "STOERUNG,    false, false, NORMAL",
            "SCHADEN,     false, false, NORMAL",
            "REKLAMATION, false, false, NORMAL",
            "RUECKGABE,   false, false, NORMAL",
            "WERKSTATT,   false, false, NORMAL",
            "RECHNUNG,    false, false, NIEDRIG",
            "FRAGE,       false, false, NIEDRIG"
    })
    void berechnetPrioritaetAusTypUndFragen(TicketTyp typ, boolean maschineSteht, boolean gefahr,
            TicketPrioritaet erwartet) {
        assertThat(TicketPrioritaet.berechne(typ, maschineSteht, gefahr)).isEqualTo(erwartet);
    }

    @Test
    void kundensichtVerbirgtMitarbeiternamenPrioritaetUndKanal() {
        var kunde = new Kunde();
        kunde.setKundennummer("K-9001");
        kunde.setVorname("Erika");
        kunde.setNachname("Muster");

        var kundenKonto = new Benutzer("kunde-erika", "$2a$04$dummy", Rolle.KUNDE, kunde);
        var mitarbeiterKonto = new Benutzer("sachbearbeiter-karl", "$2a$04$dummy", Rolle.SACHBEARBEITUNG, null);

        var ticket = new Ticket(TicketTyp.STOERUNG, TicketPrioritaet.HOCH, TicketKanal.PORTAL,
                "Motor springt nicht an", "Seit heute Morgen kein Start moeglich.", kunde, null, null, kundenKonto);
        ticket.uebernehmen(mitarbeiterKonto, LocalDateTime.of(2026, 12, 18, 10, 0));

        var kundenSicht = TicketResponse.von(ticket, false);
        assertThat(kundenSicht.prioritaet()).isNull();
        assertThat(kundenSicht.kanal()).isNull();
        assertThat(kundenSicht.zustaendig()).isNull();
        assertThat(kundenSicht.erstelltVon()).isNull();
        assertThat(kundenSicht.ersterVerfasser()).isEqualTo("Ihre Nachricht");
        assertThat(kundenSicht.toString()).doesNotContain("sachbearbeiter-karl");

        var mitarbeiterAntwort = new TicketNachricht(ticket, mitarbeiterKonto, "Wir schicken einen Techniker.", false);
        assertThat(TicketNachrichtResponse.von(mitarbeiterAntwort, false).verfasser())
                .isEqualTo("Antwort der Sachbearbeitung");
        assertThat(TicketNachrichtResponse.von(mitarbeiterAntwort, true).verfasser())
                .isEqualTo("sachbearbeiter-karl");
    }

    @Test
    void auditProtokollEnthaeltKeineFreitexte() {
        var mitarbeiter = new Benutzer("sb-test", "$2a$04$dummy", Rolle.SACHBEARBEITUNG, null);
        var maschine = new Maschine();
        maschine.setInventarnummer("M-9999");
        maschine.setBezeichnung("Testbagger");

        var ticket = new Ticket(TicketTyp.WERKSTATT, TicketPrioritaet.NORMAL, TicketKanal.INTERN,
                "Geheimer Betreff XYZ", "Geheime Beschreibung ABC", null, null, maschine, mitarbeiter);
        ticket.loesen(mitarbeiter, "Geheime Loesung 123", LocalDateTime.of(2026, 12, 18, 11, 0));

        var protokoll = TicketProtokoll.von(ticket);
        assertThat(protokoll.toString())
                .doesNotContain("Geheimer Betreff")
                .doesNotContain("Geheime Beschreibung")
                .doesNotContain("Geheime Loesung");

        var notiz = new TicketNachricht(ticket, mitarbeiter, "Geheime interne Notiz 456", true);
        var nachrichtProtokoll = TicketNachrichtProtokoll.von(notiz);
        assertThat(nachrichtProtokoll.toString()).doesNotContain("Geheime interne Notiz");
    }

    @Test
    void wartezeitSeitEingang() {
        LocalDate heute = LocalDate.of(2026, 12, 18);
        assertThat(TicketResponse.wartezeitText(LocalDateTime.of(2026, 12, 18, 9, 0), heute)).isEqualTo("heute");
        assertThat(TicketResponse.wartezeitText(LocalDateTime.of(2026, 12, 17, 16, 30), heute)).isEqualTo("seit gestern");
        assertThat(TicketResponse.wartezeitText(LocalDateTime.of(2026, 12, 15, 8, 0), heute)).isEqualTo("seit 3 Tagen");
    }
}
