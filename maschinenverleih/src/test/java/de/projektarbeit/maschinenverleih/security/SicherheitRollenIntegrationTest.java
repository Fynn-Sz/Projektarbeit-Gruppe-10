package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.KundeResponse;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Ticket 2 zu US 8: Rechte der Rollen ADMINISTRATOR und KUNDE von aussen geprueft (Sachbearbeitung und
 * Buchhaltung: {@link RechteMatrixIntegrationTest}) - echte Security-Filterkette
 * (MockMvc) und echte Datenbank (in der CI: Wegwerf-PostgreSQL mit schema.sql, Migrationen und data.sql).
 * <p>
 * Jeder Test laeuft in einer Transaktion, die am Ende zurueckgerollt wird (Testkonten, Kunden, Maschine,
 * Reservierungen). Ausnahme mit Absicht: Verweigerte Zugriffe werden in eigener Transaktion protokolliert
 * (REQUIRES_NEW) - diese Audit-Eintraege entfernt {@link #auditAufraeumen()} nach jedem Test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SicherheitRollenIntegrationTest {

    private static final String PRAEFIX = "test-rollen-";

    // Weit in der Zukunft, damit keine echte Reservierung im Weg ist
    private static final LocalDate VON = LocalDate.now().plusYears(6);
    private static final LocalDate BIS = VON.plusDays(2);

    // Gueltiger BCrypt-Hash (die Datenbank prueft das Format); mit diesen Konten meldet sich niemand per Passwort an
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
    private JdbcTemplate jdbc;

    private Benutzer admin;
    private Benutzer kundeA;
    private KundeResponse kundendatenA;
    private KundeResponse kundendatenB;
    private Long maschineId;
    private ReservierungResponse reservierungA;
    private ReservierungResponse reservierungB;

    @BeforeEach
    void testdatenAnlegen() {
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        kundendatenA = kunde("KTA-" + kennung, "Anton", "a-" + kennung + "@rollentest.example");
        kundendatenB = kunde("KTB-" + kennung, "Berta", "b-" + kennung + "@rollentest.example");
        maschineId = maschineService.anlegen(new MaschineRequest("MT-" + kennung, "Rollentest-Bagger",
                kategorieService.alle().getFirst().id(), standortService.alle().getFirst().id(), "Testwerk", 2022, 100,
                500, new BigDecimal("50.00"), null, MaschinenStatus.VERFUEGBAR)).id();
        reservierungA = reservierungService.reservieren(new ReservierungRequest(kundendatenA.id(), maschineId, VON, BIS));
        reservierungB = reservierungService.reservieren(
                new ReservierungRequest(kundendatenB.id(), maschineId, VON.plusDays(10), BIS.plusDays(10)));

        admin = benutzerRepository.save(new Benutzer(PRAEFIX + "admin-" + kennung, HASH, Rolle.ADMINISTRATOR, null));
        kundeA = benutzerRepository.save(new Benutzer(PRAEFIX + "kunde-a-" + kennung, HASH, Rolle.KUNDE,
                kundeService.lade(kundendatenA.id())));
        benutzerRepository.save(new Benutzer(PRAEFIX + "kunde-b-" + kennung, HASH, Rolle.KUNDE,
                kundeService.lade(kundendatenB.id())));
    }

    /** Laeuft nach dem Zurueckrollen: entfernt die bewusst sofort gespeicherten ZUGRIFF_VERWEIGERT-Eintraege. */
    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    private KundeResponse kunde(String kundennummer, String vorname, String email) {
        return kundeService.anlegen(new KundeRequest(kundennummer, Kundentyp.PRIVAT, null, null, vorname,
                "Rollentest", email, null, "Teststr. 1", "33602", "Bielefeld", null, null, null));
    }

    private static RequestPostProcessor als(Benutzer benutzer) {
        return user(AngemeldeterBenutzer.von(benutzer));
    }

    private List<Map<String, Object>> verweigert(Benutzer benutzer) {
        return jdbc.queryForList("SELECT tabelle, datensatz_id, neue_werte FROM audit_log "
                + "WHERE benutzer = ? AND aktion = 'ZUGRIFF_VERWEIGERT' ORDER BY id", benutzer.getBenutzername());
    }

    // ---------- Bereiche (URL-Regeln) ----------

    @Test
    void kundeErreichtSeineSeiten() throws Exception {
        for (String seite : List.of("/", "/suche", "/reservierungen", "/reservierungen/" + reservierungA.id(),
                "/meine-daten", "/konto/passwort")) {
            mvc.perform(get(seite).with(als(kundeA))).andExpect(status().isOk());
        }
        assertThat(verweigert(kundeA)).isEmpty();
    }

    @Test
    void kundeErreichtKeineMitarbeiterbereicheUndJederVersuchWirdProtokolliert() throws Exception {
        List<String> seiten = List.of("/maschinen", "/maschinen/neu", "/maschinen/import", "/maschinen/" + maschineId
                + "/bearbeiten", "/kunden", "/kunden/neu", "/kunden/import", "/benutzer", "/benutzer/neu",
                "/vorlagen/Maschinen_Import_Vorlage.xlsx", "/swagger-ui.html");
        for (String seite : seiten) {
            mvc.perform(get(seite).with(als(kundeA)))
                    .andExpect(status().isForbidden())
                    // Die Fehlerseite (error.html) zeigt diesen Text an
                    .andExpect(request().attribute("grund", ZugriffVerweigertHandler.MELDUNG));
        }
        // Auch Formulare mit gueltigem CSRF-Token kommen nicht durch
        mvc.perform(post("/maschinen").with(als(kundeA)).with(csrf()).param("bezeichnung", "Fremdbagger"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/benutzer").with(als(kundeA)).with(csrf())
                .param("benutzername", PRAEFIX + "eingeschleust").param("rolle", "ADMINISTRATOR")
                .param("passwort", "langes-Passwort-123").param("passwortWiederholung", "langes-Passwort-123"))
                .andExpect(status().isForbidden());

        assertThat(verweigert(kundeA)).hasSize(seiten.size() + 2)
                .extracting(zeile -> zeile.get("tabelle"))
                .contains("maschinen", "kunden", "benutzer", "vorlagen", "api-dokumentation");
        assertThat(benutzerRepository.existsByBenutzernameIgnoreCase(PRAEFIX + "eingeschleust")).isFalse();
    }

    @Test
    void restApiAntwortetKundenMitProblemDetails() throws Exception {
        for (String api : List.of("/api/maschinen", "/api/reservierungen", "/api/kunden", "/v3/api-docs")) {
            mvc.perform(get(api).with(als(kundeA)).accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.detail").value(ZugriffVerweigertHandler.MELDUNG))
                    .andExpect(jsonPath("$.instance").value(api));
        }
        assertThat(verweigert(kundeA)).extracting(zeile -> zeile.get("tabelle"))
                .containsExactly("api/maschinen", "api/reservierungen", "api/kunden", "api-dokumentation");
    }

    @Test
    void administratorErreichtAlleBereicheAusserMeineDaten() throws Exception {
        for (String seite : List.of("/", "/suche", "/reservierungen", "/reservierungen/" + reservierungB.id(),
                "/maschinen", "/maschinen/import", "/kunden", "/benutzer", "/benutzer/neu", "/abrechnung",
                "/konto/passwort")) {
            mvc.perform(get(seite).with(als(admin))).andExpect(status().isOk());
        }
        mvc.perform(get("/api/maschinen").with(als(admin))).andExpect(status().isOk());
        // "Meine Daten" gehoert zu einem Kundenkonto - Mitarbeiter haben keinen Kundenbezug
        mvc.perform(get("/meine-daten").with(als(admin))).andExpect(status().isForbidden());
        assertThat(verweigert(admin)).singleElement()
                .satisfies(zeile -> assertThat(zeile.get("tabelle")).isEqualTo("meine-daten"));
    }

    // ---------- Einzelne Datensaetze (IDOR-Schutz) ----------

    @Test
    void fremdeReservierungIstGesperrtUndWirdMitDatensatzProtokolliert() throws Exception {
        mvc.perform(get("/reservierungen/" + reservierungB.id()).with(als(kundeA)))
                .andExpect(status().isForbidden())
                .andExpect(request().attribute("grund", ZugriffVerweigertHandler.MELDUNG));

        assertThat(verweigert(kundeA)).singleElement().satisfies(zeile -> {
            assertThat(zeile.get("tabelle")).isEqualTo("reservierung");
            assertThat(zeile.get("datensatz_id")).isEqualTo(reservierungB.id());
            assertThat((String) zeile.get("neue_werte")).contains("GET /reservierungen/" + reservierungB.id())
                    .contains("Rolle: KUNDE");
        });
    }

    @Test
    void fremdeReservierungKannNichtStorniertWerden() throws Exception {
        mvc.perform(post("/reservierungen/" + reservierungB.id() + "/stornieren").with(als(kundeA)).with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(reservierungService.finde(reservierungB.id()).status().name()).isEqualTo("BESTAETIGT");
        assertThat(verweigert(kundeA)).singleElement()
                .satisfies(zeile -> assertThat(zeile.get("datensatz_id")).isEqualTo(reservierungB.id()));
    }

    @Test
    void eigeneReservierungKannStorniertWerden() throws Exception {
        mvc.perform(post("/reservierungen/" + reservierungA.id() + "/stornieren").with(als(kundeA)).with(csrf()))
                .andExpect(redirectedUrl("/reservierungen/" + reservierungA.id()));

        assertThat(reservierungService.finde(reservierungA.id()).status().name()).isEqualTo("STORNIERT");
    }

    @Test
    void kundeSiehtNurEigeneReservierungenOhneKundenfilter() throws Exception {
        mvc.perform(get("/reservierungen").with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Meine Reservierungen")))
                .andExpect(content().string(containsString("/reservierungen/" + reservierungA.id() + "\"")))
                .andExpect(content().string(not(containsString("/reservierungen/" + reservierungB.id() + "\""))))
                .andExpect(content().string(not(containsString("filter-kunde"))))
                .andExpect(content().string(not(containsString(kundendatenB.kundennummer()))));

        // Fremde Kunden-ID in der Adresse: abgelehnt statt still ignoriert
        mvc.perform(get("/reservierungen").param("kundeId", kundendatenB.id().toString()).with(als(kundeA)))
                .andExpect(status().isForbidden());
        assertThat(verweigert(kundeA)).singleElement().satisfies(zeile -> {
            assertThat(zeile.get("tabelle")).isEqualTo("kunde");
            assertThat(zeile.get("datensatz_id")).isEqualTo(kundendatenB.id());
        });
    }

    @Test
    void administratorSiehtAlleReservierungen() throws Exception {
        mvc.perform(get("/reservierungen").with(als(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/reservierungen/" + reservierungA.id() + "\"")))
                .andExpect(content().string(containsString("/reservierungen/" + reservierungB.id() + "\"")))
                .andExpect(content().string(containsString("filter-kunde")));
    }

    @Test
    void kundeBuchtImmerFuerSichSelbst() throws Exception {
        LocalDate von = VON.plusDays(20);
        // Ohne Kunden-ID: Der Server setzt den eigenen Kunden ein
        var ergebnis = mvc.perform(post("/reservieren").with(als(kundeA)).with(csrf())
                        .param("maschineId", maschineId.toString())
                        .param("von", von.toString()).param("bis", von.plusDays(1).toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String ziel = ergebnis.getResponse().getRedirectedUrl();
        assertThat(ziel).startsWith("/reservierungen/");
        var neu = reservierungService.finde(Long.valueOf(ziel.substring("/reservierungen/".length())));
        assertThat(neu.kundeId()).isEqualTo(kundendatenA.id());

        // Manipuliertes Formular mit fremder Kunden-ID: 403, keine Reservierung fuer den fremden Kunden
        mvc.perform(post("/reservieren").with(als(kundeA)).with(csrf())
                        .param("maschineId", maschineId.toString()).param("kundeId", kundendatenB.id().toString())
                        .param("von", von.plusDays(5).toString()).param("bis", von.plusDays(6).toString()))
                .andExpect(status().isForbidden());
        assertThat(reservierungService.alle(kundendatenB.id())).extracting(ReservierungResponse::id)
                .containsExactly(reservierungB.id());
        mvc.perform(get("/reservieren").with(als(kundeA)).param("maschineId", maschineId.toString())
                        .param("von", von.toString()).param("bis", von.plusDays(1).toString())
                        .param("kundeId", kundendatenB.id().toString()))
                .andExpect(status().isForbidden());
        assertThat(verweigert(kundeA)).hasSize(2);
    }

    @Test
    void reservierungsformularZeigtKundenNurDieEigenenDaten() throws Exception {
        mvc.perform(get("/reservieren").with(als(kundeA)).param("maschineId", maschineId.toString())
                        .param("von", VON.plusDays(30).toString()).param("bis", VON.plusDays(31).toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Buchung für")))
                .andExpect(content().string(containsString(kundendatenA.kundennummer())))
                .andExpect(content().string(not(containsString("name=\"kundeId\""))))
                .andExpect(content().string(not(containsString(kundendatenB.kundennummer()))))
                .andExpect(content().string(not(containsString("Neuen Kunden anlegen"))));
    }

    @Test
    void kundeOhneKundenbezugSiehtKeineReservierungen() throws Exception {
        // Kann es in der Datenbank nicht geben (CHECK-Regel) - die Pruefung darf sich darauf aber nicht verlassen:
        // "kein Kunde" darf nie als "alle Kunden" ausgewertet werden.
        var ohneKunde = new AngemeldeterBenutzer(-1L, PRAEFIX + "ohne-kunde", null, Rolle.KUNDE, null, true, null);
        mvc.perform(get("/reservierungen").with(user(ohneKunde))).andExpect(status().isForbidden());
        mvc.perform(get("/").with(user(ohneKunde))).andExpect(status().isForbidden());
        mvc.perform(get("/meine-daten").with(user(ohneKunde))).andExpect(status().isForbidden());
    }

    // ---------- Startseite, Navigation und Meine Daten je Rolle (AK 3) ----------

    @Test
    void navigationUndStartseiteDesKunden() throws Exception {
        mvc.perform(get("/").with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/meine-daten\"")))
                .andExpect(content().string(containsString("Meine Reservierungen")))
                .andExpect(content().string(containsString("Meine Kundendaten")))
                .andExpect(content().string(containsString("Maschine suchen")))
                // keine Mitarbeiter-Menuepunkte und -Kacheln
                .andExpect(content().string(not(containsString("href=\"/maschinen\""))))
                .andExpect(content().string(not(containsString("href=\"/maschinen/import\""))))
                .andExpect(content().string(not(containsString("href=\"/kunden\""))))
                .andExpect(content().string(not(containsString("href=\"/benutzer\""))))
                .andExpect(content().string(not(containsString("swagger-ui.html"))))
                .andExpect(content().string(not(containsString("Maschine anlegen"))))
                .andExpect(content().string(not(containsString("Excel importieren"))))
                .andExpect(content().string(not(containsString("in Wartung"))))
                // nur die eigene Reservierung, ohne Kundennamen
                .andExpect(content().string(containsString("/reservierungen/" + reservierungA.id() + "\"")))
                .andExpect(content().string(not(containsString("/reservierungen/" + reservierungB.id() + "\""))))
                .andExpect(content().string(containsString("(Kunde)")));
    }

    @Test
    void navigationUndStartseiteDesAdministrators() throws Exception {
        mvc.perform(get("/").with(als(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/maschinen\"")))
                .andExpect(content().string(containsString("href=\"/maschinen/import\"")))
                .andExpect(content().string(containsString("href=\"/kunden\"")))
                .andExpect(content().string(containsString("href=\"/benutzer\"")))
                .andExpect(content().string(containsString("swagger-ui.html")))
                .andExpect(content().string(containsString("Benutzer &amp; Rollen")))
                .andExpect(content().string(containsString("Maschine anlegen")))
                .andExpect(content().string(containsString("(Administrator)")))
                .andExpect(content().string(not(containsString("href=\"/meine-daten\""))));
    }

    @Test
    void meineDatenZeigtNurDieEigenenKundendatenOhneInterneBemerkung() throws Exception {
        mvc.perform(get("/meine-daten").with(als(kundeA)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(kundendatenA.kundennummer())))
                .andExpect(content().string(containsString(kundendatenA.email())))
                .andExpect(content().string(not(containsString(kundendatenB.kundennummer()))))
                .andExpect(content().string(not(containsString("Bemerkung"))))
                // nur lesend: kein Formular ausser "Abmelden"
                .andExpect(content().string(not(containsString("method=\"post\" action=\"/kunden"))));
    }
}
