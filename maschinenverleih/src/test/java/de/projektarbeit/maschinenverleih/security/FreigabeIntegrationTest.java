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
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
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
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import de.projektarbeit.maschinenverleih.service.mail.ReservierungsMailEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Freigabe-Ablauf: Kunde fragt an -> Sachbearbeitung bestaetigt oder lehnt mit Begruendung ab.
 * Echte Security-Filterkette (MockMvc) und echte Datenbank, jeder Test wird zurueckgerollt.
 * Mails werden nicht verschickt (AFTER_COMMIT kommt wegen des Rollbacks nie), nur die Events geprueft.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class FreigabeIntegrationTest {

    private static final String PRAEFIX = "test-freigabe-";
    private static final LocalDate VON = LocalDate.now().plusYears(9);
    private static final LocalDate BIS = VON.plusDays(3);
    private static final String HASH = new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt");
    private static final String GRUND = "Die Maschine ist an diesen Tagen zur Wartung eingeplant.";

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
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEvents events;

    @PersistenceContext
    private EntityManager entityManager;

    private final Map<Rolle, Benutzer> konten = new EnumMap<>(Rolle.class);
    private KundeResponse kunde;
    private Long maschineId;

    @BeforeEach
    void testdatenAnlegen() {
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        kunde = kundeService.anlegen(new KundeRequest("FG-" + kennung, Kundentyp.PRIVAT, null, null, "Frieda",
                "Freigabe", "f-" + kennung + "@freigabetest.example", null, "Teststr. 1", "33602", "Bielefeld",
                null, null, null));
        maschineId = maschineService.anlegen(new MaschineRequest("FG-" + kennung, "Freigabetest-Radlader",
                kategorieService.alle().getFirst().id(), standortService.alle().getFirst().id(), "Testwerk", 2023, 10,
                500, new BigDecimal("120.00"), null, MaschinenStatus.VERFUEGBAR)).id();
        for (Rolle rolle : Rolle.values()) {
            var k = rolle.brauchtKunde() ? kundeService.lade(kunde.id()) : null;
            konten.put(rolle, benutzerRepository.save(
                    new Benutzer(PRAEFIX + rolle.name().toLowerCase() + "-" + kennung, HASH, rolle, k)));
        }
    }

    @AfterEach
    void sicherheitskontextLeeren() {
        SecurityContextHolder.clearContext();
    }

    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    private RequestPostProcessor als(Rolle rolle) {
        return user(AngemeldeterBenutzer.von(konten.get(rolle)));
    }

    /** Fuer direkte Service-Aufrufe (@PreAuthorize): angemeldet als Konto der Rolle. */
    private void angemeldetAls(Rolle rolle) {
        var b = AngemeldeterBenutzer.von(konten.get(rolle));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(b, null, b.getAuthorities()));
    }

    private ReservierungResponse anfrage() {
        return reservierungService.anfragen(new ReservierungRequest(kunde.id(), maschineId, VON, BIS));
    }

    private ReservierungsStatus statusVon(Long id) {
        return reservierungService.finde(id).status();
    }

    private Long idAusWeiterleitung(String ziel) {
        return Long.valueOf(ziel.substring("/reservierungen/".length()));
    }

    // ---------- Anfragen ----------

    @Test
    void kundeStelltAnfrageUndDieMaschineIstSofortVorgemerkt() throws Exception {
        var ergebnis = mvc.perform(post("/reservieren").with(als(Rolle.KUNDE)).with(csrf())
                        .param("maschineId", maschineId.toString())
                        .param("von", VON.toString()).param("bis", BIS.toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long id = idAusWeiterleitung(ergebnis.getResponse().getRedirectedUrl());

        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);
        // vorgemerkt: taucht in der Suche nicht mehr auf, ein zweiter Kunde kann den Zeitraum nicht anfragen
        assertThat(maschineService.verfuegbare(null, null, VON, BIS)).noneMatch(m -> m.id().equals(maschineId));
        assertThatThrownBy(() -> anfrage()).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("bereits reserviert");
        // Eingangsbestaetigung, noch keine Reservierungsbestaetigung
        assertThat(events.stream(ReservierungsMailEvent.class)).extracting(ReservierungsMailEvent::typ)
                .containsExactly(ReservierungsMailEvent.Typ.ANGEFRAGT);

        mvc.perform(get("/reservierungen/" + id).with(als(Rolle.KUNDE)).flashAttr("neu", true))
                .andExpect(content().string(containsString("Anfrage gesendet!")))
                .andExpect(content().string(containsString("Unsere Sachbearbeitung prüft")))
                .andExpect(content().string(containsString("Anfrage zurückziehen")))
                .andExpect(content().string(not(containsString("Anfrage prüfen"))));
    }

    @Test
    void mitarbeiterBuchtWeiterhinSofortVerbindlich() throws Exception {
        var ergebnis = mvc.perform(post("/reservieren").with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("maschineId", maschineId.toString()).param("kundeId", kunde.id().toString())
                        .param("von", VON.toString()).param("bis", BIS.toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(statusVon(idAusWeiterleitung(ergebnis.getResponse().getRedirectedUrl())))
                .isEqualTo(ReservierungsStatus.BESTAETIGT);
    }

    @Test
    void reservierenSeiteSagtDemKundenDassErAnfragt() throws Exception {
        mvc.perform(get("/reservieren").with(als(Rolle.KUNDE)).param("maschineId", maschineId.toString())
                        .param("von", VON.toString()).param("bis", BIS.toString()))
                .andExpect(content().string(containsString("Reservierung anfragen")))
                .andExpect(content().string(not(containsString("Verbindlich reservieren"))));
        mvc.perform(get("/reservieren").with(als(Rolle.SACHBEARBEITUNG)).param("maschineId", maschineId.toString())
                        .param("von", VON.toString()).param("bis", BIS.toString()))
                .andExpect(content().string(containsString("Verbindlich reservieren")));
    }

    // ---------- Bestaetigen ----------

    @Test
    void sachbearbeitungBestaetigtDieAnfrage() throws Exception {
        Long id = anfrage().id();

        mvc.perform(get("/reservierungen/" + id).with(als(Rolle.SACHBEARBEITUNG)))
                .andExpect(content().string(containsString("Anfrage prüfen")))
                .andExpect(content().string(containsString("Anfrage bestätigen")))
                .andExpect(content().string(containsString("name=\"grund\"")))
                // kein kommentarloses Stornieren - die Sachbearbeitung entscheidet ueber die Anfrage
                .andExpect(content().string(not(containsString("/stornieren"))));

        mvc.perform(post("/reservierungen/" + id + "/bestaetigen").with(als(Rolle.SACHBEARBEITUNG)).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("meldung", containsString("wurde bestätigt")));

        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.BESTAETIGT);
        assertThat(events.stream(ReservierungsMailEvent.class)).extracting(ReservierungsMailEvent::typ)
                .containsExactly(ReservierungsMailEvent.Typ.ANGEFRAGT, ReservierungsMailEvent.Typ.BESTAETIGT);
        // Wer hat freigegeben? Steht im Audit-Log
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM audit_log WHERE tabelle = 'reservierung' AND datensatz_id = ?
                  AND aktion = 'GEAENDERT' AND benutzer = ? AND neue_werte LIKE '%BESTAETIGT%'""",
                Integer.class, id, konten.get(Rolle.SACHBEARBEITUNG).getBenutzername())).isEqualTo(1);
    }

    @Test
    void administratorDarfEbenfallsFreigeben() throws Exception {
        Long id = anfrage().id();
        mvc.perform(post("/reservierungen/" + id + "/bestaetigen").with(als(Rolle.ADMINISTRATOR)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.BESTAETIGT);
    }

    @Test
    void anfrageMitMietbeginnInDerVergangenheitWirdNichtBestaetigt() throws Exception {
        Long id = anfrage().id();
        jdbc.update("UPDATE reservierung SET von = CURRENT_DATE - 1 WHERE id = ?", id);
        entityManager.clear(); // sonst liefert Hibernate die Reservierung mit dem alten Datum aus dem Cache

        mvc.perform(post("/reservierungen/" + id + "/bestaetigen").with(als(Rolle.SACHBEARBEITUNG)).with(csrf()))
                .andExpect(flash().attribute("fehlermeldung", containsString("Vergangenheit")));
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);
    }

    // ---------- Ablehnen ----------

    @Test
    void ablehnenNurMitBegruendungUndDannIstDieMaschineWiederFrei() throws Exception {
        Long id = anfrage().id();

        mvc.perform(post("/reservierungen/" + id + "/ablehnen").with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("grund", "   "))
                .andExpect(flash().attribute("fehlermeldung", containsString("Begründung")));
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);

        mvc.perform(post("/reservierungen/" + id + "/ablehnen").with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("grund", "  " + GRUND + "  "))
                .andExpect(flash().attribute("meldung", containsString("wurde abgelehnt")));

        var abgelehnt = reservierungService.finde(id);
        assertThat(abgelehnt.status()).isEqualTo(ReservierungsStatus.ABGELEHNT);
        assertThat(abgelehnt.ablehnungsgrund()).isEqualTo(GRUND);
        assertThat(maschineService.verfuegbare(null, null, VON, BIS)).anyMatch(m -> m.id().equals(maschineId));
        assertThat(events.stream(ReservierungsMailEvent.class)).last()
                .satisfies(e -> {
                    assertThat(e.typ()).isEqualTo(ReservierungsMailEvent.Typ.ABGELEHNT);
                    assertThat(e.ablehnungsgrund()).isEqualTo(GRUND);
                });

        // Der Kunde sieht die Begruendung und kann nichts mehr stornieren
        mvc.perform(get("/reservierungen/" + id).with(als(Rolle.KUNDE)))
                .andExpect(content().string(containsString("Anfrage abgelehnt")))
                .andExpect(content().string(containsString(GRUND)))
                .andExpect(content().string(not(containsString("/stornieren"))));
    }

    @Test
    void zuLangeBegruendungWirdAbgelehnt() {
        Long id = anfrage().id();
        angemeldetAls(Rolle.SACHBEARBEITUNG);
        assertThatThrownBy(() -> reservierungService.ablehnen(id, "x".repeat(ReservierungService.MAX_GRUND + 1)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("höchstens 500 Zeichen");
    }

    // ---------- Nur offene Anfragen, nur berechtigte Rollen ----------

    @Test
    void nurOffeneAnfragenKoennenEntschiedenWerden() {
        angemeldetAls(Rolle.SACHBEARBEITUNG);
        Long bestaetigt = reservierungService.reservieren(new ReservierungRequest(kunde.id(), maschineId,
                VON.plusDays(20), BIS.plusDays(20))).id();
        assertThatThrownBy(() -> reservierungService.bestaetigen(bestaetigt))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Nur offene Anfragen");
        assertThatThrownBy(() -> reservierungService.ablehnen(bestaetigt, GRUND))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Nur offene Anfragen");

        Long abgelehnt = anfrage().id();
        reservierungService.ablehnen(abgelehnt, GRUND);
        assertThatThrownBy(() -> reservierungService.stornieren(abgelehnt))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Abgelehnte Anfragen");
    }

    @Test
    void buchhaltungUndKundeKoennenNichtFreigebenAuchNichtMitGebautenAnfragen() throws Exception {
        Long id = anfrage().id();
        for (Rolle rolle : new Rolle[] { Rolle.BUCHHALTUNG, Rolle.KUNDE }) {
            mvc.perform(post("/reservierungen/" + id + "/bestaetigen").with(als(rolle)).with(csrf()))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/reservierungen/" + id + "/ablehnen").with(als(rolle)).with(csrf()).param("grund", GRUND))
                    .andExpect(status().isForbidden());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE benutzer = ? AND aktion = 'ZUGRIFF_VERWEIGERT'",
                    Integer.class, konten.get(rolle).getBenutzername())).isEqualTo(2);
        }
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);
    }

    @Test
    void serviceIstAuchOhneUmwegUeberDieAdresseGeschuetzt() {
        Long id = anfrage().id();
        angemeldetAls(Rolle.BUCHHALTUNG);
        assertThatThrownBy(() -> reservierungService.bestaetigen(id)).isInstanceOf(AccessDeniedException.class);
        angemeldetAls(Rolle.KUNDE);
        assertThatThrownBy(() -> reservierungService.ablehnen(id, GRUND)).isInstanceOf(AccessDeniedException.class);
        SecurityContextHolder.clearContext();
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);
    }

    // ---------- Zurueckziehen ----------

    @Test
    void kundeZiehtSeineAnfrageZurueckDieSachbearbeitungNicht() throws Exception {
        Long id = anfrage().id();

        mvc.perform(post("/reservierungen/" + id + "/stornieren").with(als(Rolle.SACHBEARBEITUNG)).with(csrf()))
                .andExpect(flash().attribute("fehlermeldung", containsString("bestätigen oder mit Begründung ablehnen")));
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.ANGEFRAGT);

        mvc.perform(post("/reservierungen/" + id + "/stornieren").with(als(Rolle.KUNDE)).with(csrf()))
                .andExpect(flash().attribute("meldung", containsString("wurde zurückgezogen")));
        assertThat(statusVon(id)).isEqualTo(ReservierungsStatus.STORNIERT);
    }

    // ---------- Arbeitsliste ----------

    @Test
    void startseiteUndListeZeigenDerSachbearbeitungDieOffenenAnfragen() throws Exception {
        Long offen = anfrage().id();
        Long fest = reservierungService.reservieren(new ReservierungRequest(kunde.id(), maschineId,
                VON.plusDays(20), BIS.plusDays(20))).id();

        mvc.perform(get("/").with(als(Rolle.SACHBEARBEITUNG)))
                .andExpect(content().string(containsString("warten auf Ihre Freigabe")))
                .andExpect(content().string(containsString("/reservierungen?status=ANGEFRAGT")));
        mvc.perform(get("/").with(als(Rolle.BUCHHALTUNG)))
                .andExpect(content().string(not(containsString("warten auf Ihre Freigabe"))));
        mvc.perform(get("/").with(als(Rolle.KUNDE)))
                .andExpect(content().string(containsString("Eine Ihrer Anfragen wird")));

        mvc.perform(get("/reservierungen").param("status", "ANGEFRAGT").with(als(Rolle.SACHBEARBEITUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/reservierungen/" + offen + "\"")))
                .andExpect(content().string(not(containsString("/reservierungen/" + fest + "\""))));
        // Auch der Kunde kann filtern - aber weiterhin nur in den eigenen Reservierungen
        mvc.perform(get("/reservierungen").param("status", "BESTAETIGT").with(als(Rolle.KUNDE)))
                .andExpect(content().string(containsString("/reservierungen/" + fest + "\"")))
                .andExpect(content().string(not(containsString("/reservierungen/" + offen + "\""))));
    }
}
