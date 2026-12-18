package de.projektarbeit.maschinenverleih.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.chat.FaqKatalog;
import de.projektarbeit.maschinenverleih.chat.SynonymKatalog;
import de.projektarbeit.maschinenverleih.dto.KategorieRequest;
import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pflege des Hilfe-Assistenten unter /assistent: Rechte, Anlegen/Aendern/Loeschen mit Audit-Log, Fehlermeldungen
 * an den Feldern und die Wirkung im Chat. Alles wird zurueckgerollt. Weil bei einem Rollback kein AFTER_COMMIT-
 * Ereignis kommt, verwerfen die Tests die Zwischenspeicher selbst (die echte Aktualisierung nach dem Commit prueft
 * {@code AssistentAktualisierungIntegrationTest}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssistentPflegeIntegrationTest {

    private static final String PRAEFIX = "test-pflege-";
    private static final String HASH = new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt");

    @Autowired
    private MockMvc mvc;

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    private BenutzerRepository benutzerRepository;

    @Autowired
    private KundeService kundeService;

    @Autowired
    private KategorieService kategorieService;

    @Autowired
    private FaqKatalog faqKatalog;

    @Autowired
    private SynonymKatalog synonymKatalog;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    private String kennung;
    private String wort;
    private Benutzer admin;
    private Benutzer sachbearbeitung;
    private Benutzer buchhaltung;
    private Benutzer kunde;

    @BeforeEach
    void testdatenAnlegen() {
        kennung = UUID.randomUUID().toString().substring(0, 8);
        // ein Wort, das sonst nirgends vorkommt - so trifft die Erkennung nur die Testfrage
        wort = "pflegewort" + kennung.replaceAll("[^a-z]", "q");
        admin = benutzerRepository.save(new Benutzer(PRAEFIX + "admin-" + kennung, HASH, Rolle.ADMINISTRATOR, null));
        sachbearbeitung = benutzerRepository.save(new Benutzer(PRAEFIX + "sb-" + kennung, HASH, Rolle.SACHBEARBEITUNG, null));
        buchhaltung = benutzerRepository.save(new Benutzer(PRAEFIX + "bh-" + kennung, HASH, Rolle.BUCHHALTUNG, null));
        var kundendaten = kundeService.anlegen(new KundeRequest("KP-" + kennung, Kundentyp.PRIVAT, null, null, "Paula",
                "Pflegetest", "p-" + kennung + "@pflegetest.example", null, "Teststr. 1", "33602", "Bielefeld", null,
                null, null));
        kunde = benutzerRepository.save(new Benutzer(PRAEFIX + "kunde-" + kennung, HASH, Rolle.KUNDE,
                kundeService.lade(kundendaten.id())));
        faqKatalog.verwerfen();
        synonymKatalog.verwerfen();
    }

    @AfterTransaction
    void aufraeumen() {
        // ZUGRIFF_VERWEIGERT wird sofort gespeichert; die Zwischenspeicher koennten zurueckgerollte Daten enthalten
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
        faqKatalog.verwerfen();
        synonymKatalog.verwerfen();
    }

    // ---------- Rechte ----------

    @Test
    void nurAdministrationUndSachbearbeitungPflegen() throws Exception {
        mvc.perform(get("/assistent").with(als(admin))).andExpect(status().isOk());
        mvc.perform(get("/assistent").with(als(sachbearbeitung)))
                .andExpect(status().isOk())
                .andExpect(view().name("assistent/uebersicht"))
                .andExpect(content().string(containsString("Häufige Fragen")))
                .andExpect(content().string(containsString("aria-current=\"page\"")));
        mvc.perform(get("/assistent").with(als(buchhaltung))).andExpect(status().isForbidden());
        mvc.perform(get("/assistent/fragen/neu").with(als(kunde))).andExpect(status().isForbidden());
        mvc.perform(get("/assistent").with(anonymous())).andExpect(redirectedUrl("/anmelden"));

        // Schreiben: ohne Recht oder ohne CSRF-Token passiert nichts
        mvc.perform(frageFormular(post("/assistent/fragen").with(als(buchhaltung)).with(csrf()), "Fremde Frage?", "Text"))
                .andExpect(status().isForbidden());
        mvc.perform(frageFormular(post("/assistent/fragen").with(als(sachbearbeitung)), "Ohne Token?", "Text"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chat_faq WHERE frage IN ('Fremde Frage?', 'Ohne Token?')",
                Integer.class)).isZero();
    }

    @Test
    void menuepunktNurMitPflegerecht() throws Exception {
        mvc.perform(get("/reservierungen").with(als(sachbearbeitung)))
                .andExpect(content().string(containsString("href=\"/assistent\"")));
        mvc.perform(get("/reservierungen").with(als(buchhaltung)))
                .andExpect(content().string(not(containsString("href=\"/assistent\""))));
    }

    // ---------- Haeufige Fragen ----------

    @Test
    void frageAnlegenAendernLoeschenMitAuditUndWirkungImChat() throws Exception {
        String frage = "Gibt es den Testdienst " + kennung + "?";
        mvc.perform(frageFormular(post("/assistent/fragen").with(als(sachbearbeitung)).with(csrf()), frage,
                        "Wir haben {anzahl_maschinen} Maschinen."))
                .andExpect(redirectedUrl("/assistent"))
                .andExpect(flash().attribute("meldung", containsString("wurde angelegt")));
        Long id = jdbc.queryForObject("SELECT id FROM chat_faq WHERE frage = ?", Long.class, frage);
        entityManager.flush(); // Zielgruppen schreibt Hibernate erst beim Commit
        assertThat(jdbc.queryForList("SELECT rolle FROM chat_faq_zielgruppe WHERE faq_id = ?", String.class, id))
                .containsExactly("KUNDE");

        // Im Chat: nur fuer die Zielgruppe, Platzhalter mit aktuellem Wert
        faqKatalog.verwerfen();
        long maschinen = jdbc.queryForObject("SELECT count(*) FROM maschine WHERE status <> 'AUSSER_BETRIEB'", Long.class);
        chat(kunde, "Was ist " + wort + "?")
                .andExpect(content().string(containsString("Wir haben " + maschinen + " Maschinen.")))
                .andExpect(content().string(containsString("Schritt eins")));
        chat(sachbearbeitung, "Was ist " + wort + "?")
                .andExpect(content().string(not(containsString("Wir haben "))));

        // Aendern: Audit mit altem und neuem Stand; unveraendert speichern erzeugt keinen Eintrag
        mvc.perform(frageFormular(post("/assistent/fragen/" + id).with(als(admin)).with(csrf()), frage,
                        "Neue Antwort."))
                .andExpect(redirectedUrl("/assistent"))
                .andExpect(flash().attribute("meldung", containsString("Änderungen an der Frage")));
        mvc.perform(frageFormular(post("/assistent/fragen/" + id).with(als(admin)).with(csrf()), frage,
                        "Neue Antwort."))
                .andExpect(redirectedUrl("/assistent"));
        var geaendert = jdbc.queryForMap("SELECT alte_werte, neue_werte FROM audit_log WHERE tabelle = 'chat_faq' "
                + "AND datensatz_id = ? AND aktion = 'GEAENDERT'", id);
        assertThat(geaendert.get("alte_werte").toString()).contains("{anzahl_maschinen}");
        assertThat(geaendert.get("neue_werte").toString()).contains("Neue Antwort.");

        // Loeschen
        mvc.perform(post("/assistent/fragen/" + id + "/loeschen").with(als(sachbearbeitung)).with(csrf()))
                .andExpect(redirectedUrl("/assistent"))
                .andExpect(flash().attribute("meldung", containsString("wurde gelöscht")));
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chat_faq WHERE id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForList("SELECT aktion FROM audit_log WHERE tabelle = 'chat_faq' AND datensatz_id = ? "
                + "ORDER BY id", String.class, id)).containsExactly("ANGELEGT", "GEAENDERT", "GELOESCHT");
        assertThat(jdbc.queryForList("SELECT benutzer FROM audit_log WHERE tabelle = 'chat_faq' AND datensatz_id = ? "
                + "ORDER BY id", String.class, id))
                .containsExactly(sachbearbeitung.getBenutzername(), admin.getBenutzername(), sachbearbeitung.getBenutzername());
        mvc.perform(get("/assistent/fragen/" + id + "/bearbeiten").with(als(admin))).andExpect(status().isNotFound());
    }

    @Test
    void pflichtfelderUndFormatfehlerAmFeld() throws Exception {
        mvc.perform(post("/assistent/fragen").with(als(sachbearbeitung)).with(csrf())
                        .param("frage", " ").param("antwort", "").param("stichwoerter", "")
                        .param("reihenfolge", "zehn"))
                .andExpect(status().isOk())
                .andExpect(view().name("assistent/frage"))
                .andExpect(model().attributeHasFieldErrors("formular", "frage", "antwort", "stichwoerter", "zielgruppen",
                        "reihenfolge"))
                .andExpect(content().string(containsString("Frage ist ein Pflichtfeld")))
                .andExpect(content().string(containsString("Bitte eine ganze Zahl eingeben")))
                .andExpect(content().string(containsString("Zielgruppen: Bitte wählen Sie mindestens eine Rolle aus")))
                .andExpect(content().string(containsString("aria-invalid=\"true\"")))
                .andExpect(content().string(containsString("id=\"fehlerliste\"")));
    }

    @Test
    void fachlicheFehlerAmPassendenFeld() throws Exception {
        String vorhanden = "Wie storniere ich eine Reservierung?";
        pruefeFehler("frage", vorhanden.toUpperCase(), "gibt es schon");
        pruefeFehler("antwort", "Es gibt {unbekannt}.", "Den Platzhalter {unbekannt} gibt es nicht");
        pruefeFehler("schritte", "{falsch}", "Den Platzhalter {falsch} gibt es nicht");
        pruefeFehler("links", "Fremde Seite | https://example.invalid", "Nur Adressen innerhalb der Anwendung");
        pruefeFehler("links", "Protokoll | javascript:alert(1)", "Nur Adressen innerhalb der Anwendung");
        pruefeFehler("links", "Fremd | //example.invalid/pfad", "Nur Adressen innerhalb der Anwendung");
        pruefeFehler("links", "nur Text", "Bitte im Format");
        pruefeFehler("stichwoerter", "storn*:99", "„storn*:99“ ist ungültig");
        pruefeFehler("stichwoerter", "<script>", "ist ungültig");
        pruefeFehler("stichwoerter", "excel-export", "„excel-export“ ist ungültig");
    }

    @Test
    void texteWerdenNieAlsHtmlAusgegeben() throws Exception {
        String frage = "<b>Fett</b> " + kennung + "?";
        mvc.perform(post("/assistent/fragen").with(als(sachbearbeitung)).with(csrf())
                        .param("frage", frage).param("antwort", "<img src=x onerror=alert(1)>")
                        .param("stichwoerter", wort).param("zielgruppen", "KUNDE").param("reihenfolge", "900")
                        .param("aktiv", "true"))
                .andExpect(redirectedUrl("/assistent"));
        mvc.perform(get("/assistent").with(als(sachbearbeitung)))
                .andExpect(content().string(containsString("&lt;b&gt;Fett&lt;/b&gt; " + kennung)))
                .andExpect(content().string(not(containsString("<b>Fett</b>"))));
        // Im Chat bleibt es Text; das Skript setzt ihn mit textContent ein
        faqKatalog.verwerfen();
        chat(kunde, wort).andExpect(content().string(containsString("\"<img src=x onerror=alert(1)>\"")));
    }

    // ---------- Hinweise ----------

    @Test
    void befristeterHinweisMitPruefungUndAudit() throws Exception {
        LocalDate heute = LocalDate.now();
        hinweis(post("/assistent/hinweise"), "Falsch herum", heute.plusDays(3), heute.plusDays(1))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("formular", "gueltigBis"))
                .andExpect(content().string(containsString("Gültig bis darf nicht vor „Gültig von“ liegen.")));
        hinweis(post("/assistent/hinweise"), "Zu lang", heute, heute.plusDays(400))
                .andExpect(model().attributeHasFieldErrors("formular", "gueltigBis"));
        hinweis(post("/assistent/hinweise"), "", heute, null)
                .andExpect(model().attributeHasFieldErrors("formular", "text", "gueltigBis"));

        String text = "Testhinweis " + kennung + ": Am Freitag schließen wir um 12 Uhr.";
        hinweis(post("/assistent/hinweise"), text, heute, heute.plusDays(2))
                .andExpect(redirectedUrl("/assistent"));
        Long id = jdbc.queryForObject("SELECT id FROM chat_hinweis WHERE text = ?", Long.class, text);
        chat(kunde, Map.of("aktion", "START")).andExpect(content().string(containsString(text)));
        mvc.perform(get("/assistent").with(als(sachbearbeitung)))
                .andExpect(content().string(containsString("Wird angezeigt")));

        // In die Zukunft verschoben: nicht mehr im Chat
        hinweis(post("/assistent/hinweise/" + id), text, heute.plusDays(5), heute.plusDays(6))
                .andExpect(redirectedUrl("/assistent"));
        chat(kunde, Map.of("aktion", "START")).andExpect(content().string(not(containsString(text))));

        mvc.perform(post("/assistent/hinweise/" + id + "/loeschen").with(als(sachbearbeitung)).with(csrf()))
                .andExpect(redirectedUrl("/assistent"));
        assertThat(jdbc.queryForList("SELECT aktion FROM audit_log WHERE tabelle = 'chat_hinweis' AND datensatz_id = ? "
                + "ORDER BY id", String.class, id)).containsExactly("ANGELEGT", "GEAENDERT", "GELOESCHT");
    }

    // ---------- Eigene Begriffe ----------

    @Test
    void eigeneBegriffeWirkenInDerErkennung() throws Exception {
        String kategorieName = "Pflegekategorie" + kennung.replaceAll("[^a-z]", "q");
        Long kategorieId = kategorieService.anlegen(new KategorieRequest(kategorieName)).id();
        String begriff = "kranwagen" + kennung.replaceAll("[^a-z]", "q");

        begriff(begriff.toUpperCase(), "kategorie-" + kategorieId, null)
                .andExpect(redirectedUrl("/assistent"))
                .andExpect(flash().attribute("meldung", containsString("„" + begriff + "“ wurde angelegt")));
        begriff(begriff, "kategorie-" + kategorieId, null)
                .andExpect(model().attributeHasFieldErrors("formular", "begriff"))
                .andExpect(content().string(containsString("gibt es schon")));
        begriff(kategorieName, "wort", "preis")
                .andExpect(model().attributeHasFieldErrors("formular", "begriff"))
                .andExpect(content().string(containsString("ist schon der Name der Kategorie")));
        begriff("zwei worte", "wort", "preis").andExpect(model().attributeHasFieldErrors("formular", "begriff"));
        begriff("ersatzlos" + kennung.replaceAll("[^a-z]", "q"), "wort", "")
                .andExpect(model().attributeHasFieldErrors("formular", "ersatz"));
        begriff("unbekannt" + kennung.replaceAll("[^a-z]", "q"), "kategorie-999999999", null)
                .andExpect(model().attributeHasFieldErrors("formular", "bedeutung"));
        begriff("ohnebedeutung", "", null).andExpect(model().attributeHasFieldErrors("formular", "bedeutung"));

        synonymKatalog.verwerfen();
        chat(kunde, "Ich suche einen " + begriff)
                .andExpect(content().string(containsString(kategorieName)));

        Long id = jdbc.queryForObject("SELECT id FROM chat_synonym WHERE begriff = ?", Long.class, begriff);
        mvc.perform(post("/assistent/begriffe/" + id + "/loeschen").with(als(admin)).with(csrf()))
                .andExpect(redirectedUrl("/assistent"));
        assertThat(jdbc.queryForList("SELECT aktion FROM audit_log WHERE tabelle = 'chat_synonym' AND datensatz_id = ? "
                + "ORDER BY id", String.class, id)).containsExactly("ANGELEGT", "GELOESCHT");
    }

    // ---------- Hilfen ----------

    /** Gueltiges Formular, in dem genau ein Feld den Wert {@code wert} bekommt. */
    private void pruefeFehler(String feld, String wert, String meldung) throws Exception {
        var werte = new java.util.LinkedHashMap<String, String>(Map.of("frage", "Fehlertest " + kennung + "?",
                "antwort", "Antwort", "stichwoerter", wort, "zielgruppen", "KUNDE", "reihenfolge", "900",
                "aktiv", "true"));
        werte.put(feld, wert);
        var anfrage = post("/assistent/fragen").with(als(sachbearbeitung)).with(csrf());
        werte.forEach(anfrage::param);
        mvc.perform(anfrage)
                .andExpect(status().isOk())
                .andExpect(view().name("assistent/frage"))
                .andExpect(model().attributeHasFieldErrors("formular", feld))
                .andExpect(content().string(containsString(meldung)));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chat_faq WHERE frage LIKE 'Fehlertest%'", Integer.class))
                .as("bei Fehlern wird nichts gespeichert").isZero();
    }

    private MockHttpServletRequestBuilder frageFormular(MockHttpServletRequestBuilder anfrage, String frage,
            String antwort) {
        return anfrage.param("frage", frage)
                .param("antwort", antwort)
                .param("schritte", "Schritt eins\nSchritt zwei")
                .param("links", "Maschinen suchen | /suche")
                .param("stichwoerter", wort + ":3 testdienst:2")
                .param("zielgruppen", "KUNDE")
                .param("reihenfolge", "900")
                .param("aktiv", "true");
    }

    private ResultActions hinweis(MockHttpServletRequestBuilder anfrage, String text, LocalDate von, LocalDate bis)
            throws Exception {
        return mvc.perform(anfrage.with(als(sachbearbeitung)).with(csrf())
                .param("text", text)
                .param("gueltigVon", von == null ? "" : von.toString())
                .param("gueltigBis", bis == null ? "" : bis.toString()));
    }

    private ResultActions begriff(String begriff, String bedeutung, String ersatz) throws Exception {
        var anfrage = post("/assistent/begriffe").with(als(sachbearbeitung)).with(csrf())
                .param("begriff", begriff)
                .param("bedeutung", bedeutung);
        if (ersatz != null) {
            anfrage.param("ersatz", ersatz);
        }
        return mvc.perform(anfrage);
    }

    private ResultActions chat(Benutzer benutzer, String text) throws Exception {
        return chat(benutzer, Map.of("text", text));
    }

    private ResultActions chat(Benutzer benutzer, Map<String, Object> anfrage) throws Exception {
        return mvc.perform(post("/chat/nachricht")
                .with(als(benutzer))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(anfrage)));
    }

    private static RequestPostProcessor als(Benutzer benutzer) {
        return user(AngemeldeterBenutzer.von(benutzer));
    }
}
