package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.KundeResponse;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.dto.TicketRequest;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import de.projektarbeit.maschinenverleih.service.TicketService;
import de.projektarbeit.maschinenverleih.service.TicketService.TicketAnsicht;

/**
 * Integrationstests fuer das Ticketsystem (US 17, Stufe 1 / MVP): Rechte an allen drei Ebenen, Sichtbarkeit
 * von internen Notizen und Mitarbeiternamen, Prioritaet und Kanal, Lebenszyklus und Nebenlaeufigkeitsregeln,
 * Audit-Datenminimierung sowie Maschinen-Loeschsperre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TicketIntegrationTest {

    private static final String PRAEFIX = "test-ticket-";
    private static final LocalDate VON = LocalDate.now().plusYears(8);
    private static final LocalDate BIS = VON.plusDays(3);
    private static final String HASH = new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BenutzerRepository benutzerRepository;

    @Autowired
    private KundeService kundeService;

    @Autowired
    private MaschineService maschineService;

    @Autowired
    private KategorieService kategorieService;

    @Autowired
    private StandortService standortService;

    @Autowired
    private ReservierungService reservierungService;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private JdbcTemplate jdbc;

    private String kennung;
    private KundeResponse kundendatenA;
    private KundeResponse kundendatenB;
    private Long maschineId;
    private Long werkstattMaschineId;
    private ReservierungResponse reservierungA;
    private ReservierungResponse offeneAnfrageA;
    private ReservierungResponse reservierungB;
    private Benutzer admin;
    private Benutzer sachbearbeitung;
    private Benutzer sachbearbeitung2;
    private Benutzer buchhaltung;
    private Benutzer kundeA;
    private Benutzer kundeB;

    @BeforeEach
    void testdatenAnlegen() {
        kennung = UUID.randomUUID().toString().substring(0, 8);
        Long kategorieId = kategorieService.alle().getFirst().id();
        Long standortId = standortService.alle().getFirst().id();

        kundendatenA = kundeService.anlegen(new KundeRequest("TKA-" + kennung, Kundentyp.PRIVAT, null, null, "Anna",
                "Tickettest", "a-" + kennung + "@tickettest.example", null, "Teststr. 1", "33602", "Bielefeld",
                null, null, null));
        kundendatenB = kundeService.anlegen(new KundeRequest("TKB-" + kennung, Kundentyp.PRIVAT, null, null, "Bernd",
                "Tickettest", "b-" + kennung + "@tickettest.example", null, "Teststr. 2", "33602", "Bielefeld",
                null, null, null));

        maschineId = maschineService.anlegen(new MaschineRequest("TK-" + kennung, "Tickettest-Minibagger",
                kategorieId, standortId, "Testwerk", 2023, 120, 500, new BigDecimal("95.00"), null,
                MaschinenStatus.VERFUEGBAR)).id();
        werkstattMaschineId = maschineService.anlegen(new MaschineRequest("TKW-" + kennung, "Werkstatttest-Radlader",
                kategorieId, standortId, "Testwerk", 2022, 490, 500, new BigDecimal("140.00"), null,
                MaschinenStatus.IN_WARTUNG)).id();

        reservierungA = reservierungService.reservieren(
                new ReservierungRequest(kundendatenA.id(), maschineId, VON, BIS));
        offeneAnfrageA = reservierungService.anfragen(
                new ReservierungRequest(kundendatenA.id(), maschineId, VON.plusDays(10), BIS.plusDays(10)));
        reservierungB = reservierungService.reservieren(
                new ReservierungRequest(kundendatenB.id(), maschineId, VON.plusDays(20), BIS.plusDays(20)));

        admin = benutzerRepository.save(new Benutzer(PRAEFIX + "admin-" + kennung, HASH, Rolle.ADMINISTRATOR, null));
        sachbearbeitung = benutzerRepository.save(
                new Benutzer(PRAEFIX + "sb1-" + kennung, HASH, Rolle.SACHBEARBEITUNG, null));
        sachbearbeitung2 = benutzerRepository.save(
                new Benutzer(PRAEFIX + "sb2-" + kennung, HASH, Rolle.SACHBEARBEITUNG, null));
        buchhaltung = benutzerRepository.save(new Benutzer(PRAEFIX + "bh-" + kennung, HASH, Rolle.BUCHHALTUNG, null));
        kundeA = benutzerRepository.save(
                new Benutzer(PRAEFIX + "kundea-" + kennung, HASH, Rolle.KUNDE, kundeService.lade(kundendatenA.id())));
        kundeB = benutzerRepository.save(
                new Benutzer(PRAEFIX + "kundeb-" + kennung, HASH, Rolle.KUNDE, kundeService.lade(kundendatenB.id())));
    }

    @AfterEach
    void sicherheitskontextLeeren() {
        SecurityContextHolder.clearContext();
    }

    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    private RequestPostProcessor als(Benutzer konto) {
        return user(AngemeldeterBenutzer.von(konto));
    }

    private void angemeldetAls(Benutzer konto) {
        var principal = AngemeldeterBenutzer.von(konto);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
    }

    private int verweigert(Benutzer konto) {
        Integer anzahl = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE benutzer = ? AND aktion = 'ZUGRIFF_VERWEIGERT'",
                Integer.class, konto.getBenutzername());
        return anzahl == null ? 0 : anzahl;
    }

    private static Long idAusWeiterleitung(String ziel) {
        return Long.valueOf(ziel.substring("/tickets/".length()));
    }

    // ---------- Anlegen, Trennung je Kunde und Objektschutz (IDOR) ----------

    @Test
    void kundeMeldetAnliegenSiehtEsInEigenerListeUndFremderKundeBekommt403MitAudit() throws Exception {
        var ergebnis = mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "STOERUNG")
                        .param("reservierungId", reservierungA.id().toString())
                        .param("betreff", "Hydraulikarm ruckelt")
                        .param("beschreibung", "Seit heute Nachmittag laesst sich der Arm kaum heben.")
                        .param("maschineSteht", "true")
                        .param("gefahr", "false"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long ticketId = idAusWeiterleitung(ergebnis.getResponse().getRedirectedUrl());

        // Eigene Liste zeigt das Anliegen mit Kundenstatus "Eingegangen"
        mvc.perform(get("/tickets").with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hydraulikarm ruckelt")))
                .andExpect(content().string(containsString("Eingegangen")));

        // Liste von Kunde B enthaelt das fremde Anliegen nicht
        mvc.perform(get("/tickets").with(als(kundeB)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Hydraulikarm ruckelt"))))
                .andExpect(content().string(containsString("Sie haben noch keine Anliegen gemeldet")));

        // Direkter Aufruf durch Kunde B -> 403 und genau ein Audit-Eintrag
        mvc.perform(get("/tickets/" + ticketId).with(als(kundeB)))
                .andExpect(status().isForbidden());
        assertThat(verweigert(kundeB)).isEqualTo(1);

        // Nicht vorhandenes Ticket -> 404 (kein 403)
        mvc.perform(get("/tickets/999999999").with(als(kundeA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void kundeKannKeineInternenTypenKeineFremdeKundenIdUndKeineFremdeReservierungVerwenden() throws Exception {
        // Interne Typen per GET und POST -> 403 + Audit
        mvc.perform(get("/tickets/neu").param("typ", "RUECKGABE").with(als(kundeA)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/tickets/neu").param("typ", "WERKSTATT").with(als(kundeA)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "WERKSTATT").param("maschineId", werkstattMaschineId.toString())
                        .param("betreff", "Versuch").param("beschreibung", "Versuch"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "RUECKGABE").param("reservierungId", reservierungA.id().toString())
                        .param("betreff", "Versuch").param("beschreibung", "Versuch"))
                .andExpect(status().isForbidden());

        // Fremde Kunden-ID im POST -> 403 + Audit
        mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "FRAGE").param("kundeId", kundendatenB.id().toString())
                        .param("betreff", "Versuch").param("beschreibung", "Versuch"))
                .andExpect(status().isForbidden());

        // Fremde Reservierung im GET und POST -> 403 + Audit
        mvc.perform(get("/tickets/neu").param("reservierung", reservierungB.id().toString()).with(als(kundeA)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "STOERUNG").param("reservierungId", reservierungB.id().toString())
                        .param("betreff", "Versuch").param("beschreibung", "Versuch"))
                .andExpect(status().isForbidden());

        assertThat(verweigert(kundeA)).isEqualTo(7);
    }

    // ---------- Bedingte Pflichtfelder und interne Vorgangsarten ----------

    @Test
    void bedingtePflichtfelderUndInterneVorgangsarten() throws Exception {
        // RUECKGABE ohne Reservierung -> Feldfehler im Formular
        mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "RUECKGABE").param("betreff", "Tank leer").param("beschreibung", "Bei Ruecknahme"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fehler: Rückgabe-Abweichung erfassen")))
                .andExpect(content().string(containsString("id=\"fehlerliste\"")))
                .andExpect(content().string(containsString("Reservierung ist bei einer Rückgabe-Abweichung ein Pflichtfeld")));

        // RUECKGABE zu einer noch nicht bestaetigten Anfrage -> Feldfehler
        mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "RUECKGABE").param("reservierungId", offeneAnfrageA.id().toString())
                        .param("betreff", "Tank leer").param("beschreibung", "Bei Ruecknahme"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reservierung muss bestätigt sein")));

        // WERKSTATT ohne Maschine -> Feldfehler
        mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "WERKSTATT").param("betreff", "UVV-Pruefung").param("beschreibung", "Faellig"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Maschine ist beim Werkstattauftrag ein Pflichtfeld")));

        // Mitarbeiter waehlt Reservierung, die nicht zum gewaehlten Kunden gehoert -> Feldfehler
        mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "STOERUNG").param("kundeId", kundendatenA.id().toString())
                        .param("reservierungId", reservierungB.id().toString())
                        .param("betreff", "Falscher Bezug").param("beschreibung", "Passt nicht zusammen"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reservierung gehört nicht zum ausgewählten Kunden")));

        // Gueltige RUECKGABE: Kunde sieht sie unter "Meine Anliegen" (Art. 15 DSGVO)
        var rueckgabe = mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "RUECKGABE").param("reservierungId", reservierungA.id().toString())
                        .param("betreff", "Schaufel fehlt").param("beschreibung", "Zubehoer bei Ruecknahme unvollstaendig"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long rueckgabeId = idAusWeiterleitung(rueckgabe.getResponse().getRedirectedUrl());
        mvc.perform(get("/tickets/" + rueckgabeId).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Schaufel fehlt")))
                .andExpect(content().string(not(containsString(sachbearbeitung.getBenutzername()))));

        // Gueltiger WERKSTATT-Auftrag: Kunde hat keinen Zugriff (403 + Audit)
        var werkstatt = mvc.perform(post("/tickets").with(als(sachbearbeitung)).with(csrf())
                        .param("typ", "WERKSTATT").param("maschineId", werkstattMaschineId.toString())
                        .param("betreff", "500h-Wartung").param("beschreibung", "Oel- und Filterwechsel"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long werkstattId = idAusWeiterleitung(werkstatt.getResponse().getRedirectedUrl());
        mvc.perform(get("/tickets/" + werkstattId).with(als(kundeA)))
                .andExpect(status().isForbidden());
        assertThat(verweigert(kundeA)).isEqualTo(1);
    }

    // ---------- Prioritaet und Kanal ----------

    @Test
    void prioritaetUndKanalWerdenServerseitigBestimmtUndManipulierteParameterIgnoriert() throws Exception {
        // Kunde schickt bei FRAGE manipuliert prioritaet=KRITISCH, gefahr=true und kanal=INTERN mit -> NIEDRIG + PORTAL
        var frage = mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "FRAGE")
                        .param("betreff", "Bedienungsanleitung")
                        .param("beschreibung", "Wo finde ich das Handbuch?")
                        .param("prioritaet", "KRITISCH")
                        .param("gefahr", "true")
                        .param("kanal", "INTERN"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long frageId = idAusWeiterleitung(frage.getResponse().getRedirectedUrl());

        angemeldetAls(sachbearbeitung);
        var frageTicket = ticketService.finde(frageId, true);
        assertThat(frageTicket.prioritaet()).isEqualTo(TicketPrioritaet.NIEDRIG);
        assertThat(frageTicket.kanal()).isEqualTo(TicketKanal.PORTAL);
        SecurityContextHolder.clearContext();

        // Kunde ueber den Hilfe-Assistenten mit Gefahr -> KRITISCH + ASSISTENT
        var gefahr = mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "SCHADEN")
                        .param("betreff", "Hydraulikschlauch geplatzt")
                        .param("beschreibung", "Oel laeuft auf Gehweg")
                        .param("gefahr", "true")
                        .param("prioritaet", "NIEDRIG")
                        .param("kanal", "ASSISTENT"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long gefahrId = idAusWeiterleitung(gefahr.getResponse().getRedirectedUrl());

        angemeldetAls(sachbearbeitung);
        var gefahrTicket = ticketService.finde(gefahrId, true);
        assertThat(gefahrTicket.prioritaet()).isEqualTo(TicketPrioritaet.KRITISCH);
        assertThat(gefahrTicket.kanal()).isEqualTo(TicketKanal.ASSISTENT);

        // Mitarbeiter legt Kundentyp an -> TELEFON; internen Typ -> INTERN
        var telefonTicket = ticketService.anlegen(new TicketRequest(TicketTyp.RECHNUNG, kundendatenA.id(), null, null,
                "Telefonische Rechnungsfrage", "Kunde rief an", false, false, TicketPrioritaet.HOCH), "PORTAL");
        assertThat(telefonTicket.kanal()).isEqualTo(TicketKanal.TELEFON);
        assertThat(telefonTicket.prioritaet()).isEqualTo(TicketPrioritaet.HOCH);

        var internTicket = ticketService.anlegen(new TicketRequest(TicketTyp.WERKSTATT, null, null, werkstattMaschineId,
                "Bremsen pruefen", "Vor naechster Vermietung", false, false, null), "PORTAL");
        assertThat(internTicket.kanal()).isEqualTo(TicketKanal.INTERN);
        assertThat(internTicket.prioritaet()).isEqualTo(TicketPrioritaet.NORMAL);
        SecurityContextHolder.clearContext();

        // Vom Mitarbeiter fuer den Kunden erfasst: Der erste Verlaufseintrag ist fuer den Kunden keine "Antwort"
        mvc.perform(get("/tickets/" + telefonTicket.id()).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Erfasst von der Sachbearbeitung")))
                .andExpect(content().string(not(containsString("Antwort der Sachbearbeitung"))))
                .andExpect(content().string(not(containsString(sachbearbeitung.getBenutzername()))));
    }

    // ---------- Sichtbarkeit: Interne Notizen, Mitarbeiternamen und End-to-End-Lebenszyklus ----------

    @Test
    void kompletterLebenszyklusUndStrikteTrennungVonInternenNotizenUndMitarbeiternamen() throws Exception {
        // 1. Kunde meldet Stoerung
        var angelegt = mvc.perform(post("/tickets").with(als(kundeA)).with(csrf())
                        .param("typ", "STOERUNG")
                        .param("reservierungId", reservierungA.id().toString())
                        .param("betreff", "Kettenantrieb klemmt")
                        .param("beschreibung", "Rechte Kette blockiert auf der Baustelle.")
                        .param("maschineSteht", "true")
                        .param("gefahr", "true"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long id = idAusWeiterleitung(angelegt.getResponse().getRedirectedUrl());

        // 2. Sachbearbeitung sieht den Arbeitslisten-Hinweis auf der Startseite, Buchhaltung nicht
        angemeldetAls(sachbearbeitung);
        var kz = ticketService.kennzahlenMitarbeiter();
        SecurityContextHolder.clearContext();
        String erwarteterTitel = kz.offen() == 1 ? "1 offenes Ticket" : kz.offen() + " offene Tickets";
        mvc.perform(get("/").with(als(sachbearbeitung)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(erwarteterTitel)))
                .andExpect(content().string(containsString("nicht zugewiesen, " + kz.kritisch() + " kritisch")));
        mvc.perform(get("/").with(als(buchhaltung)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/tickets"))));

        // 3. Sachbearbeitung uebernimmt, schreibt interne Notiz und antwortet mit "Auf Antwort des Kunden warten"
        mvc.perform(post("/tickets/" + id + "/uebernehmen").with(als(sachbearbeitung)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/tickets/" + id + "/notiz").with(als(sachbearbeitung)).with(csrf())
                        .param("text", "STRENG_GEHEIME_INTERNE_NOTIZ_4711: Ersatzteil im Lager Bielefeld reserviert."))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/tickets/" + id + "/antwort").with(als(sachbearbeitung)).with(csrf())
                        .param("text", "Bitte senden Sie uns die genaue Adresse der Baustelle.")
                        .param("warten", "true"))
                .andExpect(status().is3xxRedirection());

        // Mitarbeiter-Detailseite zeigt interne Notiz mit Kennzeichnung, Benutzernamen und Prioritaet
        mvc.perform(get("/tickets/" + id).with(als(sachbearbeitung)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("STRENG_GEHEIME_INTERNE_NOTIZ_4711")))
                .andExpect(content().string(containsString("Interne Notiz – für Kunden nicht sichtbar")))
                .andExpect(content().string(containsString(sachbearbeitung.getBenutzername())))
                .andExpect(content().string(containsString("Kritisch (P1)")));

        // Kunden-Startseite weist auf wartende Rueckmeldung hin
        mvc.perform(get("/").with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 Ihrer Anliegen wartet")))
                .andExpect(content().string(containsString("auf Ihre Rückmeldung")));

        // Kunden-Detailseite zeigt die oeffentliche Antwort als "Antwort der Sachbearbeitung",
        // aber WEDER die interne Notiz NOCH den Benutzernamen des Mitarbeiters NOCH die Prioritaet NOCH den Kanal
        mvc.perform(get("/tickets/" + id).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bitte senden Sie uns die genaue Adresse der Baustelle.")))
                .andExpect(content().string(containsString("Antwort der Sachbearbeitung")))
                .andExpect(content().string(containsString("Wartet auf Ihre Antwort")))
                .andExpect(content().string(not(containsString("STRENG_GEHEIME_INTERNE_NOTIZ_4711"))))
                .andExpect(content().string(not(containsString("Interne Notiz"))))
                .andExpect(content().string(not(containsString(sachbearbeitung.getBenutzername()))))
                .andExpect(content().string(not(containsString("Kritisch (P1)"))))
                .andExpect(content().string(not(containsString("Kundenportal"))));

        // 4. Kunde antwortet -> Status wechselt zurueck auf IN_BEARBEITUNG
        mvc.perform(post("/tickets/" + id + "/antwort").with(als(kundeA)).with(csrf())
                        .param("text", "Baustelle Industriestrasse 14, Einfahrt Nord."))
                .andExpect(status().is3xxRedirection());
        angemeldetAls(sachbearbeitung);
        assertThat(ticketService.finde(id, true).status()).isEqualTo(TicketStatus.IN_BEARBEITUNG);
        SecurityContextHolder.clearContext();

        // 5. Loesen ohne Text ergibt Fehler, mit Text -> GELOEST
        mvc.perform(post("/tickets/" + id + "/loesen").with(als(sachbearbeitung)).with(csrf())
                        .param("loesung", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("fehlermeldung", containsString("Lösung")));
        mvc.perform(post("/tickets/" + id + "/loesen").with(als(sachbearbeitung)).with(csrf())
                        .param("loesung", "Fremdkoerper aus Laufwerk entfernt, Probelauf erfolgreich."))
                .andExpect(status().is3xxRedirection());

        angemeldetAls(sachbearbeitung);
        assertThat(ticketService.finde(id, true).status()).isEqualTo(TicketStatus.GELOEST);
        assertThat(ticketService.finde(id, true).geloestAm()).isNotNull();
        SecurityContextHolder.clearContext();

        // Solange das Ticket geloest ist, sieht der Kunde die Loesung
        mvc.perform(get("/tickets/" + id).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fremdkoerper aus Laufwerk entfernt")));

        // 6. Kunde oeffnet wieder -> Status IN_BEARBEITUNG, geloest_am wird auf NULL zurueckgesetzt
        mvc.perform(post("/tickets/" + id + "/wiedereroeffnen").with(als(kundeA)).with(csrf())
                        .param("grund", "Nach 10 Minuten klemmt die Kette erneut."))
                .andExpect(status().is3xxRedirection());

        angemeldetAls(sachbearbeitung);
        var wiederOffen = ticketService.finde(id, true);
        assertThat(wiederOffen.status()).isEqualTo(TicketStatus.IN_BEARBEITUNG);
        assertThat(wiederOffen.geloestAm()).isNull();
        SecurityContextHolder.clearContext();

        // Nach dem Wiederoeffnen zeigt keine Detailseite die ueberholte Loesung mehr an
        mvc.perform(get("/tickets/" + id).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Fremdkoerper aus Laufwerk entfernt"))))
                .andExpect(content().string(not(containsString("loesung-titel"))));
        mvc.perform(get("/tickets/" + id).with(als(sachbearbeitung)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("loesung-titel"))));

        // 7. Sachbearbeitung loest erneut und schliesst endgueltig -> GESCHLOSSEN (schreibgeschuetzt)
        mvc.perform(post("/tickets/" + id + "/loesen").with(als(sachbearbeitung)).with(csrf())
                        .param("loesung", "Spannzylinder vor Ort getauscht."))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/tickets/" + id + "/schliessen").with(als(sachbearbeitung)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        angemeldetAls(sachbearbeitung);
        var geschlossen = ticketService.finde(id, true);
        assertThat(geschlossen.status()).isEqualTo(TicketStatus.GESCHLOSSEN);
        assertThat(geschlossen.geschlossenAm()).isNotNull();
        SecurityContextHolder.clearContext();

        // Beim geschlossenen Ticket steht wieder die (neue) Loesung auf der Kundenseite
        mvc.perform(get("/tickets/" + id).with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Spannzylinder vor Ort getauscht.")))
                .andExpect(content().string(not(containsString("Fremdkoerper aus Laufwerk entfernt"))));
    }

    // ---------- Tabellarischer Test aller Statusuebergaenge (Abschnitt 6 & 17.3) ----------

    @ParameterizedTest(name = "Ausgangsstatus {0} + Aktion {1} -> erwartet {2}")
    @CsvSource({
            // Erlaubte Uebergaenge
            "NEU,              UEBERNEHMEN,           200, IN_BEARBEITUNG",
            "IN_BEARBEITUNG,   ZUWEISEN,              200, IN_BEARBEITUNG",
            "WARTET_AUF_KUNDE, ZUWEISEN,              200, WARTET_AUF_KUNDE",
            "NEU,              ANTWORT_MITARBEITER,   200, IN_BEARBEITUNG",
            "NEU,              ANTWORT_WARTEN,        200, WARTET_AUF_KUNDE",
            "WARTET_AUF_KUNDE, ANTWORT_KUNDE,         200, IN_BEARBEITUNG",
            "NEU,              ANTWORT_KUNDE,         200, NEU",
            "NEU,              NOTIZ,                 200, NEU",
            "GELOEST,          NOTIZ,                 200, GELOEST",
            "NEU,              PRIORITAET,            200, NEU",
            "NEU,              LOESEN,                200, GELOEST",
            "WARTET_AUF_KUNDE, LOESEN,                200, GELOEST",
            "GELOEST,          WIEDER_OEFFNEN_KUNDE,  200, IN_BEARBEITUNG",
            "GELOEST,          WIEDER_OEFFNEN_MITARB, 200, IN_BEARBEITUNG",
            "GELOEST,          SCHLIESSEN,            200, GESCHLOSSEN",
            "NEU,              DIREKT_SCHLIESSEN,     200, GESCHLOSSEN",
            "WARTET_AUF_KUNDE, DIREKT_SCHLIESSEN,     200, GESCHLOSSEN",
            // Unzulaessige Uebergaenge -> 409 CONFLICT
            "NEU,              WIEDER_OEFFNEN_KUNDE,  409, NEU",
            "IN_BEARBEITUNG,   WIEDER_OEFFNEN_MITARB, 409, IN_BEARBEITUNG",
            "GELOEST,          UEBERNEHMEN,           409, GELOEST",
            "GELOEST,          ZUWEISEN,              409, GELOEST",
            "GELOEST,          PRIORITAET,            409, GELOEST",
            "GELOEST,          ANTWORT_MITARBEITER,   409, GELOEST",
            "GELOEST,          ANTWORT_KUNDE,         409, GELOEST",
            "GELOEST,          LOESEN,                409, GELOEST",
            // Bei GESCHLOSSEN ist jede Aktion schreibgeschuetzt (409 CONFLICT)
            "GESCHLOSSEN,      UEBERNEHMEN,           409, GESCHLOSSEN",
            "GESCHLOSSEN,      ZUWEISEN,              409, GESCHLOSSEN",
            "GESCHLOSSEN,      PRIORITAET,            409, GESCHLOSSEN",
            "GESCHLOSSEN,      ANTWORT_MITARBEITER,   409, GESCHLOSSEN",
            "GESCHLOSSEN,      ANTWORT_KUNDE,         409, GESCHLOSSEN",
            "GESCHLOSSEN,      NOTIZ,                 409, GESCHLOSSEN",
            "GESCHLOSSEN,      LOESEN,                409, GESCHLOSSEN",
            "GESCHLOSSEN,      WIEDER_OEFFNEN_KUNDE,  409, GESCHLOSSEN",
            "GESCHLOSSEN,      WIEDER_OEFFNEN_MITARB, 409, GESCHLOSSEN",
            "GESCHLOSSEN,      SCHLIESSEN,            409, GESCHLOSSEN"
    })
    void statusUebergaengeZentralErzwungen(TicketStatus startStatus, String aktion, int erwarteterCode,
            TicketStatus erwarteterEndStatus) {
        Long id = erzeugeTicketInStatus(startStatus);

        if (erwarteterCode == 200) {
            fuehreAktionAus(id, aktion);
        } else {
            assertThatThrownBy(() -> fuehreAktionAus(id, aktion))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(e -> ((ResponseStatusException) e).getStatusCode().value())
                    .isEqualTo(erwarteterCode);
        }

        angemeldetAls(sachbearbeitung);
        assertThat(ticketService.finde(id, true).status()).isEqualTo(erwarteterEndStatus);
    }

    private Long erzeugeTicketInStatus(TicketStatus zielStatus) {
        angemeldetAls(kundeA);
        Long id = ticketService.anlegen(new TicketRequest(TicketTyp.STOERUNG, null, reservierungA.id(), null,
                "Uebergangstest", "Beschreibung", false, false, null), null).id();
        angemeldetAls(sachbearbeitung);
        switch (zielStatus) {
            case NEU -> {
            }
            case IN_BEARBEITUNG -> ticketService.antwortVonMitarbeiter(id, "Erste Rueckmeldung", false);
            case WARTET_AUF_KUNDE -> ticketService.antwortVonMitarbeiter(id, "Bitte Foto nachreichen", true);
            case GELOEST -> ticketService.loesen(id, "Vorab geloest");
            case GESCHLOSSEN -> ticketService.schliessen(id, "Direkt abgeschlossen");
        }
        return id;
    }

    private void fuehreAktionAus(Long id, String aktion) {
        switch (aktion) {
            case "UEBERNEHMEN" -> {
                angemeldetAls(sachbearbeitung2);
                ticketService.uebernehmen(id);
            }
            case "ZUWEISEN" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.zuweisen(id, sachbearbeitung2.getId());
            }
            case "PRIORITAET" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.prioritaetAendern(id, TicketPrioritaet.HOCH);
            }
            case "ANTWORT_MITARBEITER" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.antwortVonMitarbeiter(id, "Antwort ohne Warten", false);
            }
            case "ANTWORT_WARTEN" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.antwortVonMitarbeiter(id, "Antwort mit Warten", true);
            }
            case "ANTWORT_KUNDE" -> {
                angemeldetAls(kundeA);
                ticketService.antwortVonKunde(id, "Rueckmeldung des Kunden");
            }
            case "NOTIZ" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.notiz(id, "Interne Anmerkung");
            }
            case "LOESEN" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.loesen(id, "Problem behoben");
            }
            case "WIEDER_OEFFNEN_KUNDE" -> {
                angemeldetAls(kundeA);
                ticketService.wiederOeffnen(id, "Fehler tritt wieder auf");
            }
            case "WIEDER_OEFFNEN_MITARB" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.wiederOeffnen(id, "Nacharbeit erforderlich");
            }
            case "SCHLIESSEN" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.schliessen(id, null);
            }
            case "DIREKT_SCHLIESSEN" -> {
                angemeldetAls(sachbearbeitung);
                ticketService.schliessen(id, "Duplikat zu bestehendem Ticket");
            }
            default -> throw new IllegalArgumentException("Unbekannte Aktion: " + aktion);
        }
    }

    // ---------- Nebenlaeufigkeit, Zuweisungspruefung und @PreAuthorize ----------

    @Test
    void uebernehmenBereitsZugewiesenenTicketsErgibt409UndUngueltigeZuweisungErgibt400() {
        angemeldetAls(kundeA);
        Long id = ticketService.anlegen(new TicketRequest(TicketTyp.STOERUNG, null, null, null,
                "Uebernahmetest", "Beschreibung", false, false, null), null).id();

        angemeldetAls(sachbearbeitung);
        ticketService.uebernehmen(id);

        // Zweiter Mitarbeiter kommt zu spaet -> 409 mit Namen des ersten Bearbeiters
        angemeldetAls(sachbearbeitung2);
        assertThatThrownBy(() -> ticketService.uebernehmen(id))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    var rse = (ResponseStatusException) e;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(rse.getReason()).isEqualTo(
                            "Das Ticket wurde inzwischen von " + sachbearbeitung.getBenutzername() + " übernommen.");
                });

        // Zuweisung an Buchhaltung, Kundenkonto oder deaktiviertes Sachbearbeitungskonto -> 400
        angemeldetAls(sachbearbeitung);
        assertThatThrownBy(() -> ticketService.zuweisen(id, buchhaltung.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> ticketService.zuweisen(id, kundeA.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Benutzer inaktiv = new Benutzer(PRAEFIX + "inaktiv-" + kennung, HASH, Rolle.SACHBEARBEITUNG, null);
        inaktiv.setAktiv(false);
        Long inaktivId = benutzerRepository.save(inaktiv).getId();
        assertThatThrownBy(() -> ticketService.zuweisen(id, inaktivId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Zuweisung an aktiven Administrator funktioniert
        assertThat(ticketService.zuweisen(id, admin.getId()).zustaendig()).isEqualTo(admin.getBenutzername());
    }

    @Test
    void serviceMethodenSindAuchDirektDurchPreAuthorizeGeschuetzt() {
        angemeldetAls(kundeA);
        Long id = ticketService.anlegen(new TicketRequest(TicketTyp.FRAGE, null, null, null,
                "Rechtetest", "Beschreibung", false, false, null), null).id();

        for (Benutzer unberechtigt : List.of(buchhaltung, kundeA)) {
            angemeldetAls(unberechtigt);
            assertThatThrownBy(() -> ticketService.alle(TicketAnsicht.OFFEN, null))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> ticketService.uebernehmen(id)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> ticketService.notiz(id, "Notiz")).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> ticketService.loesen(id, "Loesung")).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> ticketService.schliessen(id, "Grund")).isInstanceOf(AccessDeniedException.class);
        }
    }

    // ---------- Audit-Log (Datenminimierung) und Maschinen-Loeschsperre ----------

    @Test
    void auditProtokolliertAnlageUndAenderungenOhneFreitexte() {
        String geheimerBetreff = "AUDIT_GEHEIM_BETREFF_" + kennung;
        String geheimeBeschreibung = "AUDIT_GEHEIM_BESCHREIBUNG_" + kennung;
        String geheimeNotiz = "AUDIT_GEHEIM_NOTIZ_" + kennung;
        String geheimeLoesung = "AUDIT_GEHEIM_LOESUNG_" + kennung;

        angemeldetAls(kundeA);
        Long id = ticketService.anlegen(new TicketRequest(TicketTyp.STOERUNG, null, reservierungA.id(), null,
                geheimerBetreff, geheimeBeschreibung, true, false, null), null).id();

        angemeldetAls(sachbearbeitung);
        ticketService.uebernehmen(id);
        ticketService.notiz(id, geheimeNotiz);
        ticketService.loesen(id, geheimeLoesung);

        List<Map<String, Object>> eintraege = jdbc.queryForList(
                "SELECT aktion, tabelle, alte_werte, neue_werte FROM audit_log "
                        + "WHERE (tabelle = 'ticket' AND datensatz_id = ?) "
                        + "   OR (tabelle = 'ticket_nachricht' AND neue_werte LIKE ?)",
                id, "%ticketId=" + id + "%");

        // 1x ANGELEGT ticket, 2x GEAENDERT ticket (uebernehmen + loesen), 1x ANGELEGT ticket_nachricht
        assertThat(eintraege).hasSize(4);
        String gesamterAuditText = eintraege.toString();
        assertThat(gesamterAuditText)
                .doesNotContain(geheimerBetreff)
                .doesNotContain(geheimeBeschreibung)
                .doesNotContain(geheimeNotiz)
                .doesNotContain(geheimeLoesung);
    }

    @Test
    void maschineMitTicketKannNichtGeloeschtWerden() {
        angemeldetAls(sachbearbeitung);
        ticketService.anlegen(new TicketRequest(TicketTyp.WERKSTATT, null, null, werkstattMaschineId,
                "Pruefung", "UVV-Pruefung", false, false, null), null);

        assertThatThrownBy(() -> maschineService.loeschen(werkstattMaschineId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> {
                    var rse = (ResponseStatusException) e;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(rse.getReason()).isEqualTo(
                            "Maschine hat Tickets und kann nicht gelöscht werden – bitte stattdessen den Status „Außer Betrieb“ setzen");
                });
    }

    @Test
    void kundenDrosselBegrenztAufZehnNeueAnliegenProStunde() throws Exception {
        KundeResponse drosselKunde = kundeService.anlegen(new KundeRequest("TKD-" + kennung, Kundentyp.PRIVAT, null,
                null, "Dora", "Drosseltest", "d-" + kennung + "@tickettest.example", null, "Teststr. 3", "33602",
                "Bielefeld", null, null, null));
        Benutzer vielmelder = benutzerRepository.save(
                new Benutzer(PRAEFIX + "drossel-" + kennung, HASH, Rolle.KUNDE, kundeService.lade(drosselKunde.id())));

        for (int i = 1; i <= 10; i++) {
            mvc.perform(post("/tickets").with(als(vielmelder)).with(csrf())
                            .param("typ", "FRAGE")
                            .param("betreff", "Frage " + i)
                            .param("beschreibung", "Beschreibung " + i))
                    .andExpect(status().is3xxRedirection());
        }

        mvc.perform(post("/tickets").with(als(vielmelder)).with(csrf())
                        .param("typ", "FRAGE")
                        .param("betreff", "Frage 11")
                        .param("beschreibung", "Beschreibung 11"))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("bereits 10 Anliegen gemeldet")));
    }
}
