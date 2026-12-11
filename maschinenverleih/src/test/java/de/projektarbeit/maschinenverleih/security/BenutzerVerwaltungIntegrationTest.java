package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.BenutzerAendernRequest;
import de.projektarbeit.maschinenverleih.dto.BenutzerAnlegenRequest;
import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.KundeResponse;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.KundeService;

/**
 * Ticket 2 zu US 8: Benutzer- und Rollenverwaltung - Anlegen, Aendern, (De-)Aktivieren, Audit-Trail,
 * Validierung (400/404/409), Schutz des letzten Administrators und sofortiges Beenden von Sitzungen.
 * <p>
 * Jeder Test laeuft in einer Transaktion, die am Ende zurueckgerollt wird - auch die fachlichen Audit-Eintraege
 * (ANGELEGT, GEAENDERT, PASSWORT_GEAENDERT) gehoeren zu ihr und sind im Test sichtbar. Was bewusst in eigener
 * Transaktion gespeichert wird (Anmeldeversuche, verweigerte Zugriffe), entfernt {@link #auditAufraeumen()}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BenutzerVerwaltungIntegrationTest {

    private static final String PRAEFIX = "test-benutzer-";
    private static final String PASSWORT = "Start-Passwort-2026";

    // Testkonten mit niedrigem BCrypt-Kostenfaktor (schneller); die Anmeldung prueft sie wie jeden BCrypt-Hash
    private static final BCryptPasswordEncoder SCHNELL = new BCryptPasswordEncoder(4);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BenutzerVerwaltungService service;

    @Autowired
    private BenutzerRepository repository;

    @Autowired
    private KundeService kundeService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    private String kennung;
    private Benutzer admin;
    private KundeResponse kunde1;
    private KundeResponse kunde2;

    @BeforeEach
    void testdatenAnlegen() {
        kennung = UUID.randomUUID().toString().substring(0, 8);
        admin = repository.save(new Benutzer(PRAEFIX + "admin-" + kennung, SCHNELL.encode(PASSWORT), Rolle.ADMINISTRATOR, null));
        kunde1 = kunde("KB1-" + kennung);
        kunde2 = kunde("KB2-" + kennung);
    }

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    /** Laeuft nach dem Zurueckrollen: entfernt die bewusst sofort gespeicherten Audit-Eintraege der Testkonten. */
    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    // ---------- Hilfen ----------

    private KundeResponse kunde(String kundennummer) {
        return kundeService.anlegen(new KundeRequest(kundennummer, Kundentyp.PRIVAT, null, null, "Konto", "Benutzertest",
                kundennummer.toLowerCase() + "@benutzertest.example", null, "Teststr. 2", "33602", "Bielefeld",
                null, null, null));
    }

    private Benutzer kundenkonto(String name, KundeResponse kunde) {
        return repository.save(new Benutzer(PRAEFIX + name + "-" + kennung, SCHNELL.encode(PASSWORT), Rolle.KUNDE,
                kundeService.lade(kunde.id())));
    }

    /** Fuer direkte Service-Aufrufe: als Benutzer angemeldet sein (der Service ist mit @PreAuthorize geschuetzt). */
    private static void alsAngemeldet(Benutzer benutzer) {
        var angemeldet = AngemeldeterBenutzer.von(benutzer);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(angemeldet, null, angemeldet.getAuthorities()));
    }

    private RequestPostProcessor alsAdmin() {
        return user(AngemeldeterBenutzer.von(admin));
    }

    private static BenutzerAnlegenRequest anlegen(String name, Rolle rolle, Long kundeId, String passwort, String wiederholung) {
        return new BenutzerAnlegenRequest(name, rolle, kundeId, passwort, wiederholung);
    }

    private static void erwarteFehler(ThrowingCallable aufruf, HttpStatus status, String meldung) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, fehler -> {
            assertThat(fehler.getStatusCode()).isEqualTo(status);
            assertThat(fehler.getReason()).contains(meldung);
        });
    }

    private List<String> auditAktionen(Benutzer konto) {
        return jdbc.queryForList("SELECT aktion FROM audit_log WHERE tabelle = 'benutzer' AND datensatz_id = ? ORDER BY id",
                String.class, konto.getId());
    }

    private MockHttpSession anmelden(String benutzername, String passwort) throws Exception {
        var ergebnis = mvc.perform(formLogin("/anmelden").userParameter("benutzername").passwordParam("passwort")
                        .user(benutzername).password(passwort))
                .andExpect(authenticated().withUsername(benutzername))
                .andReturn();
        return (MockHttpSession) ergebnis.getRequest().getSession(false);
    }

    // ---------- Anlegen (AK 1) ----------

    @Test
    void verwaltungLegtKundenkontoMitBcryptHashAnUndProtokolliertEs() throws Exception {
        String name = PRAEFIX + "neu-" + kennung;
        mvc.perform(post("/benutzer").with(alsAdmin()).with(csrf())
                        .param("benutzername", name).param("rolle", "KUNDE").param("kundeId", kunde1.id().toString())
                        .param("passwort", PASSWORT).param("passwortWiederholung", PASSWORT))
                .andExpect(redirectedUrl("/benutzer"))
                .andExpect(flash().attribute("meldung", containsString(name)));

        var neu = repository.findByBenutzernameIgnoreCase(name).orElseThrow();
        assertThat(neu.getRolle()).isEqualTo(Rolle.KUNDE);
        assertThat(neu.getKundeId()).isEqualTo(kunde1.id());
        assertThat(neu.isAktiv()).isTrue();
        assertThat(neu.getPasswortHash()).startsWith("$2a$12$").doesNotContain(PASSWORT);
        assertThat(passwordEncoder.matches(PASSWORT, neu.getPasswortHash())).isTrue();

        var audit = jdbc.queryForMap("SELECT benutzer, alte_werte, neue_werte FROM audit_log "
                + "WHERE tabelle = 'benutzer' AND datensatz_id = ? AND aktion = 'ANGELEGT'", neu.getId());
        assertThat(audit.get("benutzer")).isEqualTo(admin.getBenutzername());
        assertThat(audit.get("alte_werte")).isNull();
        assertThat((String) audit.get("neue_werte")).contains("benutzername=" + name, "rolle=KUNDE", "kundeId=" + kunde1.id())
                .doesNotContain(PASSWORT).doesNotContain("$2a$");

        // Das neue Konto kann sich sofort mit dem Startpasswort anmelden und hat die Rolle KUNDE
        mvc.perform(formLogin("/anmelden").userParameter("benutzername").passwordParam("passwort").user(name).password(PASSWORT))
                .andExpect(authenticated().withUsername(name).withRoles("KUNDE"));
    }

    /** Mitarbeiterkonten (Administrator, Sachbearbeitung, Buchhaltung) haben nie einen Kunden - auch wenn einer mitkommt. */
    @ParameterizedTest
    @EnumSource(value = Rolle.class, names = { "ADMINISTRATOR", "SACHBEARBEITUNG", "BUCHHALTUNG" })
    void mitarbeiterkontoHatNieEinenKunden(Rolle rolle) {
        alsAngemeldet(admin);
        var neu = service.anlegen(anlegen(PRAEFIX + "ma-" + rolle.name().toLowerCase() + "-" + kennung, rolle,
                kunde2.id(), PASSWORT, PASSWORT));

        assertThat(neu.rolle()).isEqualTo(rolle);
        assertThat(neu.kundeId()).isNull();
    }

    // ---------- Validierung (400 / 404 / 409) ----------

    @Test
    void anlegenPrueftAlleRegeln() {
        alsAngemeldet(admin);
        String name = PRAEFIX + "regeln-" + kennung;

        erwarteFehler(() -> service.anlegen(anlegen(name, Rolle.KUNDE, null, PASSWORT, PASSWORT)),
                HttpStatus.BAD_REQUEST, "Kunde ist bei der Rolle Kunde ein Pflichtfeld");
        erwarteFehler(() -> service.anlegen(anlegen(name, Rolle.ADMINISTRATOR, null, "zu-kurz-11", "zu-kurz-11")),
                HttpStatus.BAD_REQUEST, "mindestens 12 Zeichen");
        String zuLang = "ä".repeat(37); // 37 Zeichen, aber 74 Bytes - BCrypt verarbeitet nur 72
        erwarteFehler(() -> service.anlegen(anlegen(name, Rolle.ADMINISTRATOR, null, zuLang, zuLang)),
                HttpStatus.BAD_REQUEST, "höchstens 72 Zeichen");
        erwarteFehler(() -> service.anlegen(anlegen(name, Rolle.ADMINISTRATOR, null, PASSWORT, PASSWORT + "x")),
                HttpStatus.BAD_REQUEST, "Wiederholung stimmt nicht");
        erwarteFehler(() -> service.anlegen(anlegen(name, Rolle.KUNDE, -1L, PASSWORT, PASSWORT)),
                HttpStatus.NOT_FOUND, "Kunde mit ID -1");
        assertThat(repository.existsByBenutzernameIgnoreCase(name)).isFalse();

        // Eindeutigkeit: Benutzername (Gross-/Kleinschreibung egal) und ein Konto je Kunde
        service.anlegen(anlegen(name, Rolle.KUNDE, kunde1.id(), PASSWORT, PASSWORT));
        erwarteFehler(() -> service.anlegen(anlegen(name.toUpperCase(), Rolle.ADMINISTRATOR, null, PASSWORT, PASSWORT)),
                HttpStatus.CONFLICT, "bereits vergeben");
        erwarteFehler(() -> service.anlegen(anlegen(PRAEFIX + "zweites-" + kennung, Rolle.KUNDE, kunde1.id(), PASSWORT, PASSWORT)),
                HttpStatus.CONFLICT, "Kunde " + kunde1.kundennummer() + " hat bereits ein Benutzerkonto");
        var anderes = kundenkonto("anderes", kunde2);
        erwarteFehler(() -> service.aendern(anderes.getId(), new BenutzerAendernRequest(Rolle.KUNDE, kunde1.id(), null, null, false)),
                HttpStatus.CONFLICT, "hat bereits ein Benutzerkonto");
        erwarteFehler(() -> service.aendern(-1L, new BenutzerAendernRequest(Rolle.ADMINISTRATOR, null, null, null, false)),
                HttpStatus.NOT_FOUND, "Benutzerkonto mit ID -1 nicht gefunden");
        assertThat(repository.existsByBenutzernameIgnoreCase(PRAEFIX + "zweites-" + kennung)).isFalse();
    }

    @Test
    void formularZeigtFehlerAmFeldUndSchreibtPasswoerterNieZurueck() throws Exception {
        mvc.perform(post("/benutzer").with(alsAdmin()).with(csrf())
                        .param("benutzername", "").param("rolle", "KUNDE").param("kundeId", "")
                        .param("passwort", "geheimes-Passwort-1").param("passwortWiederholung", "geheimes-Passwort-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>Fehler: Benutzer anlegen")))
                .andExpect(content().string(containsString("Benutzername ist ein Pflichtfeld")))
                .andExpect(content().string(not(containsString("geheimes-Passwort-1"))));

        String name = PRAEFIX + "web-" + kennung;
        mvc.perform(post("/benutzer").with(alsAdmin()).with(csrf())
                        .param("benutzername", name).param("rolle", "KUNDE")
                        .param("passwort", PASSWORT).param("passwortWiederholung", PASSWORT))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kunde ist bei der Rolle Kunde ein Pflichtfeld")))
                .andExpect(content().string(containsString("href=\"#kundeId\"")))
                .andExpect(content().string(not(containsString(PASSWORT))));
        assertThat(repository.existsByBenutzernameIgnoreCase(name)).isFalse();
    }

    // ---------- Aendern: Audit alt/neu und Sitzungen (AK 4, AK 5) ----------

    @Test
    void rollenwechselWirdMitAltUndNeuProtokolliertUndBeendetDieSitzungSofort() throws Exception {
        var konto = kundenkonto("rolle", kunde1);
        var sitzung = anmelden(konto.getBenutzername(), PASSWORT);
        mvc.perform(get("/meine-daten").session(sitzung)).andExpect(status().isOk());

        mvc.perform(post("/benutzer/" + konto.getId()).with(alsAdmin()).with(csrf())
                        .param("rolle", "ADMINISTRATOR").param("kundeId", kunde1.id().toString()))
                .andExpect(redirectedUrl("/benutzer"));

        assertThat(jdbc.queryForObject("SELECT rolle FROM benutzer WHERE id = ?", String.class, konto.getId()))
                .isEqualTo("ADMINISTRATOR");
        assertThat(jdbc.queryForObject("SELECT kunde_id FROM benutzer WHERE id = ?", Long.class, konto.getId())).isNull();
        var audit = jdbc.queryForMap("SELECT benutzer, alte_werte, neue_werte FROM audit_log "
                + "WHERE tabelle = 'benutzer' AND datensatz_id = ? AND aktion = 'GEAENDERT'", konto.getId());
        assertThat(audit.get("benutzer")).isEqualTo(admin.getBenutzername());
        assertThat((String) audit.get("alte_werte")).contains("rolle=KUNDE", "kundeId=" + kunde1.id());
        assertThat((String) audit.get("neue_werte")).contains("rolle=ADMINISTRATOR", "kundeId=null");

        // Die alte Sitzung (noch mit den Rechten der Rolle KUNDE) gilt nicht mehr
        mvc.perform(get("/meine-daten").session(sitzung)).andExpect(redirectedUrl("/anmelden?abgelaufen"));
    }

    @Test
    void deaktivierenBeendetSitzungenUndVerhindertDieAnmeldung() throws Exception {
        var konto = kundenkonto("deaktiviert", kunde1);
        var sitzung = anmelden(konto.getBenutzername(), PASSWORT);

        mvc.perform(post("/benutzer/" + konto.getId() + "/deaktivieren").with(alsAdmin()).with(csrf()))
                .andExpect(redirectedUrl("/benutzer"))
                .andExpect(flash().attribute("meldung", containsString("deaktiviert")));

        mvc.perform(get("/").session(sitzung)).andExpect(redirectedUrl("/anmelden?abgelaufen"));
        mvc.perform(formLogin("/anmelden").userParameter("benutzername").passwordParam("passwort")
                        .user(konto.getBenutzername()).password(PASSWORT))
                .andExpect(redirectedUrl("/anmelden?fehler"))
                .andExpect(unauthenticated());

        // Wieder aktiviert: Anmeldung klappt wieder; beide Wechsel stehen im Audit-Trail
        mvc.perform(post("/benutzer/" + konto.getId() + "/aktivieren").with(alsAdmin()).with(csrf()))
                .andExpect(redirectedUrl("/benutzer"));
        anmelden(konto.getBenutzername(), PASSWORT);
        assertThat(auditAktionen(konto)).containsExactly("GEAENDERT", "GEAENDERT");
    }

    @Test
    void neuesPasswortDurchDieVerwaltungHebtDieSperreAufUndErscheintNieImAudit() throws Exception {
        var konto = kundenkonto("passwort", kunde1);
        konto.setFehlversuche(5);
        konto.setGesperrtBis(LocalDateTime.now().plusMinutes(10));
        repository.saveAndFlush(konto);
        String neu = "Neues-Passwort-von-der-Verwaltung";

        mvc.perform(post("/benutzer/" + konto.getId()).with(alsAdmin()).with(csrf())
                        .param("rolle", "KUNDE").param("kundeId", kunde1.id().toString())
                        .param("passwort", neu).param("passwortWiederholung", neu))
                .andExpect(redirectedUrl("/benutzer"));

        var geladen = repository.findById(konto.getId()).orElseThrow();
        assertThat(passwordEncoder.matches(neu, geladen.getPasswortHash())).isTrue();
        assertThat(geladen.getFehlversuche()).isZero();
        assertThat(geladen.getGesperrtBis()).isNull();
        // GEAENDERT: "gesperrt" wechselt von true auf false; PASSWORT_GEAENDERT: wer, wann, welches Konto
        assertThat(auditAktionen(konto)).containsExactly("GEAENDERT", "PASSWORT_GEAENDERT");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE datensatz_id = ? AND tabelle = 'benutzer' "
                + "AND (COALESCE(alte_werte, '') || COALESCE(neue_werte, '') LIKE ? "
                + "OR COALESCE(alte_werte, '') || COALESCE(neue_werte, '') LIKE '%$2a$%')",
                Long.class, konto.getId(), "%" + neu + "%")).isZero();

        anmelden(konto.getBenutzername(), neu);
    }

    @Test
    void sperreAufhebenSetztDieFehlversucheZurueck() throws Exception {
        var konto = kundenkonto("sperre", kunde1);
        konto.setFehlversuche(5);
        konto.setGesperrtBis(LocalDateTime.now().plusMinutes(10));
        repository.saveAndFlush(konto);

        mvc.perform(get("/benutzer/" + konto.getId() + "/bearbeiten").with(alsAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kontosperre jetzt aufheben")));
        mvc.perform(post("/benutzer/" + konto.getId()).with(alsAdmin()).with(csrf())
                        .param("rolle", "KUNDE").param("kundeId", kunde1.id().toString()).param("sperreAufheben", "true"))
                .andExpect(redirectedUrl("/benutzer"));

        var geladen = repository.findById(konto.getId()).orElseThrow();
        assertThat(geladen.getFehlversuche()).isZero();
        assertThat(geladen.getGesperrtBis()).isNull();
        assertThat(passwordEncoder.matches(PASSWORT, geladen.getPasswortHash())).isTrue(); // Passwort unveraendert
        assertThat(auditAktionen(konto)).containsExactly("GEAENDERT");
    }

    @Test
    void benutzernameBleibtUnveraendertUndOhneAenderungEntstehtKeinAuditEintrag() throws Exception {
        var konto = kundenkonto("fest", kunde1);

        mvc.perform(post("/benutzer/" + konto.getId()).with(alsAdmin()).with(csrf())
                        .param("benutzername", PRAEFIX + "umbenannt-" + kennung)
                        .param("rolle", "KUNDE").param("kundeId", kunde1.id().toString()))
                .andExpect(redirectedUrl("/benutzer"));

        assertThat(jdbc.queryForObject("SELECT benutzername FROM benutzer WHERE id = ?", String.class, konto.getId()))
                .isEqualTo(PRAEFIX + "fest-" + kennung);
        assertThat(auditAktionen(konto)).isEmpty();
    }

    // ---------- Letzter Administrator (AK 6) ----------

    @Test
    void letzterAktiverAdministratorKannWederDeaktiviertNochZumKundenWerden() throws Exception {
        // Nur in dieser Transaktion (wird zurueckgerollt): alle anderen Administratorkonten deaktivieren
        jdbc.update("UPDATE benutzer SET aktiv = false WHERE rolle = 'ADMINISTRATOR' AND id <> ?", admin.getId());
        alsAngemeldet(admin);

        erwarteFehler(() -> service.statusWechseln(admin.getId(), false),
                HttpStatus.CONFLICT, BenutzerVerwaltungService.LETZTER_ADMIN);
        erwarteFehler(() -> service.aendern(admin.getId(), new BenutzerAendernRequest(Rolle.KUNDE, kunde1.id(), null, null, false)),
                HttpStatus.CONFLICT, BenutzerVerwaltungService.LETZTER_ADMIN);

        // Ueber die Oberflaeche: verstaendliche Meldung, "Deaktivieren" ist fuer ihn ausgeblendet
        mvc.perform(post("/benutzer/" + admin.getId() + "/deaktivieren").with(alsAdmin()).with(csrf()))
                .andExpect(redirectedUrl("/benutzer"))
                .andExpect(flash().attribute("fehlermeldung", BenutzerVerwaltungService.LETZTER_ADMIN));
        mvc.perform(get("/benutzer").with(alsAdmin()))
                .andExpect(content().string(containsString("Letztes aktives Administratorkonto")))
                .andExpect(content().string(not(containsString("/benutzer/" + admin.getId() + "/deaktivieren"))));
        assertThat(jdbc.queryForObject("SELECT aktiv FROM benutzer WHERE id = ?", Boolean.class, admin.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT rolle FROM benutzer WHERE id = ?", String.class, admin.getId()))
                .isEqualTo("ADMINISTRATOR");

        // Mit einem zweiten aktiven Administrator ist es erlaubt - danach ist dieser der letzte
        var zweiter = repository.save(new Benutzer(PRAEFIX + "admin2-" + kennung, SCHNELL.encode(PASSWORT), Rolle.ADMINISTRATOR, null));
        alsAngemeldet(admin);
        assertThat(service.statusWechseln(admin.getId(), false).aktiv()).isFalse();
        erwarteFehler(() -> service.statusWechseln(zweiter.getId(), false),
                HttpStatus.CONFLICT, BenutzerVerwaltungService.LETZTER_ADMIN);
    }

    // ---------- Schutz und Anzeige ----------

    @Test
    void benutzerverwaltungIstAuchAmServiceGeschuetzt() {
        alsAngemeldet(kundenkonto("kein-admin", kunde1));
        assertThatThrownBy(() -> service.alle()).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.statusWechseln(admin.getId(), false)).isInstanceOf(AccessDeniedException.class);

        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> service.alle()).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        assertThat(repository.findById(admin.getId()).orElseThrow().isAktiv()).isTrue();
    }

    @Test
    void listeUndFormularZeigenKontenAberNieEinenPasswortHash() throws Exception {
        var konto = kundenkonto("liste", kunde1);

        mvc.perform(get("/benutzer").with(alsAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(konto.getBenutzername())))
                .andExpect(content().string(containsString(kunde1.kundennummer())))
                .andExpect(content().string(containsString("Ihr eigenes Konto")))
                .andExpect(content().string(not(containsString("$2a$"))));
        // Bearbeiten: der eigene Kunde ist waehlbar
        mvc.perform(get("/benutzer/" + konto.getId() + "/bearbeiten").with(alsAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(kunde1.kundennummer())))
                .andExpect(content().string(not(containsString("$2a$"))));
        // Neues Konto: Kunde 1 hat schon eines und ist nicht waehlbar, Kunde 2 schon
        mvc.perform(get("/benutzer/neu").with(alsAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(kunde1.kundennummer()))))
                .andExpect(content().string(containsString(kunde2.kundennummer())));
    }
}
