package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;

/**
 * Anmeldung von aussen geprueft: echte Security-Filterkette (MockMvc) und echte Datenbank
 * (in der CI: Wegwerf-PostgreSQL mit schema.sql + allen Migrationen).
 *
 * Bewusst OHNE @Transactional: Fehlversuche und Sperre werden in eigenen Transaktionen gespeichert
 * (genau das soll geprueft werden). Deshalb raeumt jeder Test seine Testkonten und deren
 * Audit-Eintraege am Ende selbst wieder auf.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SicherheitAnmeldungIntegrationTest {

    private static final String PASSWORT = "richtiges-Passwort-123";
    private static final String FEHLERTEXT = "Benutzername oder Passwort falsch";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BenutzerRepository repository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    private String name;
    private Benutzer benutzer;

    @BeforeEach
    void testkontoAnlegen() {
        name = "test-anmeldung-" + UUID.randomUUID().toString().substring(0, 8);
        benutzer = repository.save(new Benutzer(name, passwordEncoder.encode(PASSWORT), Rolle.ADMINISTRATOR, null));
    }

    @AfterEach
    void aufraeumen() {
        // alle Eintraege der Testkonten - seit Ticket 2 auch ZUGRIFF_VERWEIGERT (z. B. fehlendes CSRF-Token)
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE 'test-anmeldung-%'");
        jdbc.update("DELETE FROM benutzer WHERE benutzername LIKE 'test-anmeldung-%'");
    }

    private Benutzer neuGeladen() {
        return repository.findById(benutzer.getId()).orElseThrow();
    }

    private List<String> auditAktionen(String benutzername) {
        return jdbc.queryForList("SELECT aktion FROM audit_log WHERE tabelle = 'benutzer' AND benutzer = ? ORDER BY id",
                String.class, benutzername);
    }

    // ---------- Zugriff ohne Anmeldung ----------

    @Test
    void geschuetzteSeitenLeitenAufDieAnmeldungUm() throws Exception {
        for (String seite : List.of("/", "/suche", "/reservierungen", "/maschinen", "/maschinen/import", "/kunden",
                "/kunden/import", "/konto/passwort", "/swagger-ui.html", "/api/maschinen")) {
            mvc.perform(get(seite))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/anmelden"));
        }
    }

    @Test
    void anmeldeseiteUndStylesheetSindOhneAnmeldungErreichbar() throws Exception {
        mvc.perform(get("/anmelden"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("autocomplete=\"current-password\"")))
                // ohne Anmeldung keine Navigation
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("hauptnavigation"))));
        mvc.perform(get("/css/app.css")).andExpect(status().isOk());
    }

    @Test
    void angemeldeterBenutzerWirdVonDerAnmeldeseiteZurStartseiteGeleitet() throws Exception {
        mvc.perform(get("/anmelden").with(user(AngemeldeterBenutzer.von(benutzer))))
                .andExpect(redirectedUrl("/"));
    }

    // ---------- CSRF ----------

    @Test
    void formulareOhneCsrfTokenWerdenAbgelehnt() throws Exception {
        var angemeldet = user(AngemeldeterBenutzer.von(benutzer));
        mvc.perform(post("/anmelden").param("benutzername", name).param("passwort", PASSWORT))
                .andExpect(status().isForbidden());
        mvc.perform(post("/abmelden").with(angemeldet)).andExpect(status().isForbidden());
        mvc.perform(post("/konto/passwort").with(angemeldet)
                .param("altesPasswort", PASSWORT).param("neuesPasswort", "x").param("neuesPasswortWiederholung", "x"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/maschinen/import").file(new MockMultipartFile("datei", "leer.xlsx", null, new byte[] {1}))
                .with(angemeldet)).andExpect(status().isForbidden());
        // Passwort darf sich durch die abgelehnten Anfragen nicht geaendert haben
        assertThat(passwordEncoder.matches(PASSWORT, neuGeladen().getPasswortHash())).isTrue();
    }

    @Test
    void formulareMitCsrfTokenFunktionieren() throws Exception {
        var angemeldet = user(AngemeldeterBenutzer.von(benutzer));
        mvc.perform(formLogin("/anmelden").userParameter("benutzername").passwordParam("passwort").user(name).password(PASSWORT))
                .andExpect(authenticated().withUsername(name));
        // Ungueltige Datei: Import meldet einen Fehler, aber die Anfrage kommt durch (kein 403)
        mvc.perform(multipart("/maschinen/import").file(new MockMultipartFile("datei", "leer.xlsx", null, new byte[] {1}))
                .with(angemeldet).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/abmelden").with(angemeldet).with(csrf()))
                .andExpect(redirectedUrl("/anmelden?abgemeldet"))
                .andExpect(unauthenticated());
    }

    // ---------- Anmeldung ----------

    private org.springframework.test.web.servlet.ResultActions anmelden(String benutzername, String passwort) throws Exception {
        return mvc.perform(formLogin("/anmelden").userParameter("benutzername").passwordParam("passwort")
                .user(benutzername).password(passwort));
    }

    @Test
    void richtigesPasswortMeldetAnUndMerktDenZeitpunkt() throws Exception {
        anmelden(name.toUpperCase(), PASSWORT) // Gross-/Kleinschreibung des Namens egal
                .andExpect(redirectedUrl("/"))
                .andExpect(authenticated().withUsername(name).withAuthentication(auth -> assertThat(auth.getAuthorities())
                        .extracting(GrantedAuthority::getAuthority)
                        .contains("ROLE_ADMINISTRATOR", "BENUTZER_VERWALTEN", "API_NUTZEN")));
        assertThat(neuGeladen().getLetzteAnmeldung()).isNotNull();
    }

    @Test
    void alleAnmeldefehlerZeigenDieselbeMeldung() throws Exception {
        anmelden(name, "falsches-Passwort-1").andExpect(redirectedUrl("/anmelden?fehler")).andExpect(unauthenticated());
        anmelden("test-anmeldung-gibt-es-nicht", PASSWORT).andExpect(redirectedUrl("/anmelden?fehler"));
        var konto = neuGeladen();
        konto.setGesperrtBis(LocalDateTime.now().plusMinutes(10));
        repository.save(konto);
        anmelden(name, PASSWORT).andExpect(redirectedUrl("/anmelden?fehler")).andExpect(unauthenticated());

        mvc.perform(get("/anmelden").param("fehler", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(FEHLERTEXT)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Fehler: Anmelden")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("role=\"alert\"")));
    }

    @Test
    void unbekannterBenutzernameWirdOhneDatensatzProtokolliert() throws Exception {
        anmelden("test-anmeldung-unbekannt", "egal-egal-egal");

        assertThat(jdbc.queryForList(
                "SELECT datensatz_id FROM audit_log WHERE benutzer = 'test-anmeldung-unbekannt' AND aktion = 'ANMELDUNG_FEHLGESCHLAGEN'",
                Long.class)).containsExactly((Long) null);
    }

    @Test
    void fuenfFehlversucheSperrenDasKontoFuer15Minuten() throws Exception {
        for (int i = 1; i <= AnmeldeversuchService.MAX_FEHLVERSUCHE; i++) {
            anmelden(name, "falsches-Passwort-" + i).andExpect(redirectedUrl("/anmelden?fehler"));
        }

        var konto = neuGeladen();
        assertThat(konto.getFehlversuche()).isEqualTo(5);
        assertThat(konto.getGesperrtBis())
                .isBetween(LocalDateTime.now().plusMinutes(14), LocalDateTime.now().plusMinutes(16));
        assertThat(auditAktionen(name)).containsExactly("ANMELDUNG_FEHLGESCHLAGEN", "ANMELDUNG_FEHLGESCHLAGEN",
                "ANMELDUNG_FEHLGESCHLAGEN", "ANMELDUNG_FEHLGESCHLAGEN", "ANMELDUNG_FEHLGESCHLAGEN", "KONTO_GESPERRT");

        // 6. Versuch mit dem RICHTIGEN Passwort: trotzdem abgelehnt, Sperre wird nicht verlaengert
        anmelden(name, PASSWORT).andExpect(redirectedUrl("/anmelden?fehler")).andExpect(unauthenticated());
        assertThat(neuGeladen().getGesperrtBis()).isEqualTo(konto.getGesperrtBis());

        // Sperre abgelaufen -> Anmeldung klappt wieder, Zaehler steht auf 0
        konto = neuGeladen();
        konto.setGesperrtBis(LocalDateTime.now().minusSeconds(1));
        repository.save(konto);
        anmelden(name, PASSWORT).andExpect(authenticated().withUsername(name));
        assertThat(neuGeladen().getFehlversuche()).isZero();
        assertThat(neuGeladen().getGesperrtBis()).isNull();
    }

    @Test
    void deaktiviertesKontoKannSichNichtAnmelden() throws Exception {
        var konto = neuGeladen();
        konto.setAktiv(false);
        repository.save(konto);

        anmelden(name, PASSWORT).andExpect(redirectedUrl("/anmelden?fehler")).andExpect(unauthenticated());
    }

    // ---------- Passwort aendern ----------

    @Test
    void passwortAendernPrueftAltesPasswortUndMindestlaenge() throws Exception {
        var angemeldet = user(AngemeldeterBenutzer.von(benutzer));

        mvc.perform(post("/konto/passwort").with(angemeldet).with(csrf())
                        .param("altesPasswort", "falsches-Passwort").param("neuesPasswort", "neues-Passwort-789")
                        .param("neuesPasswortWiederholung", "neues-Passwort-789"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Das aktuelle Passwort ist falsch.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<title>Fehler: Passwort ändern")))
                // eingegebene Passwoerter werden nicht zurueck in die Seite geschrieben
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("neues-Passwort-789"))));

        mvc.perform(post("/konto/passwort").with(angemeldet).with(csrf())
                        .param("altesPasswort", PASSWORT).param("neuesPasswort", "zu-kurz-11")
                        .param("neuesPasswortWiederholung", "zu-kurz-11"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("mindestens 12 Zeichen")));

        assertThat(passwordEncoder.matches(PASSWORT, neuGeladen().getPasswortHash())).isTrue();
    }

    @Test
    void passwortAendernSpeichertBcryptHashUndProtokolliert() throws Exception {
        String neu = "neues-Passwort-789";

        mvc.perform(post("/konto/passwort").with(user(AngemeldeterBenutzer.von(benutzer))).with(csrf())
                        .param("altesPasswort", PASSWORT).param("neuesPasswort", neu)
                        .param("neuesPasswortWiederholung", neu))
                .andExpect(redirectedUrl("/"));

        var konto = neuGeladen();
        assertThat(konto.getPasswortHash()).startsWith("$2a$12$").doesNotContain(neu);
        assertThat(passwordEncoder.matches(neu, konto.getPasswortHash())).isTrue();
        assertThat(auditAktionen(name)).containsExactly("PASSWORT_GEAENDERT");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE neue_werte LIKE ? OR alte_werte LIKE ?",
                Long.class, "%" + neu + "%", "%" + neu + "%")).isZero();

        anmelden(name, PASSWORT).andExpect(unauthenticated());
        anmelden(name, neu).andExpect(authenticated().withUsername(name));
    }
}
