package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.dto.KategorieRequest;
import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.StandortRequest;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hilfe-Assistent ueber die echte Schnittstelle POST /chat/nachricht: Anmeldung und CSRF, Rechte je Rolle,
 * gefuehrte Suche, Freitext und der Umgang mit ungueltigen Eingaben.
 * <p>
 * Eigene Kategorie, eigener Standort und eigene Maschinen je Test - so stoeren weder echte Daten noch andere
 * Tests. Alles wird am Ende zurueckgerollt; nur die bewusst sofort gespeicherten ZUGRIFF_VERWEIGERT-Eintraege
 * entfernt {@link #auditAufraeumen()}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChatIntegrationTest {

    private static final String PRAEFIX = "test-chat-";
    private static final String HASH = new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt");
    private static final LocalDate VON = LocalDate.now().plusDays(30);
    private static final LocalDate BIS = VON.plusDays(2);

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
    private StandortService standortService;

    @Autowired
    private MaschineService maschineService;

    @Autowired
    private ReservierungService reservierungService;

    @Autowired
    private JdbcTemplate jdbc;

    private String kennung;
    private String kategorieName;
    private Long kategorieId;
    private Long standortId;
    private Long freieMaschine;
    private Long reservierteMaschine;
    private Long kundeId;
    private Benutzer kunde;
    private Benutzer sachbearbeitung;
    private Benutzer buchhaltung;

    @BeforeEach
    void testdatenAnlegen() {
        kennung = UUID.randomUUID().toString().substring(0, 8);
        // Nur Buchstaben, damit die Freitext-Erkennung den Namen als ein Wort findet
        kategorieName = "Chattestkategorie" + kennung.replaceAll("[^a-z]", "x");
        kategorieId = kategorieService.anlegen(new KategorieRequest(kategorieName)).id();
        standortId = standortService.anlegen(new StandortRequest("Chatteststadt" + kennung.replaceAll("[^a-z]", "x"),
                "Testweg 1", "33602", "Chatteststadt" + kennung.replaceAll("[^a-z]", "x"))).id();
        freieMaschine = maschine("CF-" + kennung, "Freie Testmaschine");
        reservierteMaschine = maschine("CR-" + kennung, "Belegte Testmaschine");

        var kundendaten = kundeService.anlegen(new KundeRequest("KC-" + kennung, Kundentyp.PRIVAT, null, null, "Clara",
                "Chattest", "c-" + kennung + "@chattest.example", null, "Teststr. 1", "33602", "Bielefeld", null, null,
                null));
        kundeId = kundendaten.id();
        reservierungService.reservieren(new ReservierungRequest(kundeId, reservierteMaschine, VON, BIS));

        kunde = benutzerRepository.save(new Benutzer(PRAEFIX + "kunde-" + kennung, HASH, Rolle.KUNDE,
                kundeService.lade(kundeId)));
        sachbearbeitung = benutzerRepository.save(new Benutzer(PRAEFIX + "sb-" + kennung, HASH, Rolle.SACHBEARBEITUNG,
                null));
        buchhaltung = benutzerRepository.save(new Benutzer(PRAEFIX + "bh-" + kennung, HASH, Rolle.BUCHHALTUNG, null));
    }

    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    // ---------- Anmeldung und CSRF ----------

    @Test
    void ohneAnmeldungAntwortetDerAssistentNicht() throws Exception {
        mvc.perform(post("/chat/nachricht").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"aktion\":\"START\"}"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/anmelden"));
    }

    @Test
    void ohneCsrfTokenWirdAbgelehnt() throws Exception {
        mvc.perform(post("/chat/nachricht").with(user(AngemeldeterBenutzer.von(kunde)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"aktion\":\"START\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void chatfensterGibtEsNurNachDerAnmeldung() throws Exception {
        mvc.perform(get("/").with(user(AngemeldeterBenutzer.von(kunde))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"chat-oeffnen\"")))
                .andExpect(content().string(containsString("role=\"log\"")))
                .andExpect(content().string(containsString("/js/chat.js")));
        mvc.perform(get("/anmelden"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("chat-oeffnen"))))
                .andExpect(content().string(not(containsString("/js/chat.js"))));
    }

    // ---------- Start und Rechte je Rolle ----------

    @Test
    void startvorschlaegePassenZurRolle() throws Exception {
        frage(kunde, Map.of("aktion", "START"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].typ").value("text"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Maschine suchen")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Wie läuft eine Reservierung ab?")))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Wie bearbeite ich offene Anfragen?"))));
        frage(sachbearbeitung, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Maschine suchen")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Wie bearbeite ich offene Anfragen?")))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Wie läuft eine Reservierung ab?"))));
        // Buchhaltung darf nicht suchen (wie /suche) - also auch kein Vorschlag dafuer
        frage(buchhaltung, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Maschine suchen"))))
                .andExpect(jsonPath("$.vorschlaege[*].text",
                        hasItem("Wo finde ich die Abrechnung und den Excel-Export?")));
        frage(buchhaltung, Map.of("aktion", "THEMEN"))
                .andExpect(jsonPath("$.vorschlaege[*].aktion", everyItem(not("MASCHINE_SUCHEN"))));
    }

    @Test
    void buchhaltungBekommtKeineSucheUndDerVersuchWirdProtokolliert() throws Exception {
        frage(buchhaltung, Map.of("aktion", "MASCHINE_SUCHEN",
                        "parameter", Map.of("kategorie", kategorieId.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("nicht freigeschaltet")))
                .andExpect(jsonPath("$.bausteine[*].typ", not(hasItem("karten"))));
        assertThat(verweigerteZugriffe(buchhaltung)).isEqualTo(1);
    }

    @Test
    void freitextDerBuchhaltungZurSucheIstKeinAngriff() throws Exception {
        frage(buchhaltung, Map.of("text", "Ich suche einen " + kategorieName))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("nicht freigeschaltet")));
        assertThat(verweigerteZugriffe(buchhaltung)).isZero();
    }

    @Test
    void kundeBekommtKeineFaqFuerMitarbeiter() throws Exception {
        String anfragenBearbeiten = faqId("Wie bearbeite ich offene Anfragen?");
        frage(kunde, Map.of("aktion", "FAQ", "parameter", Map.of("thema", anfragenBearbeiten)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"))
                .andExpect(content().string(not(containsString("Bestätigen"))));
        assertThat(verweigerteZugriffe(kunde)).isEqualTo(1);
        // Die Sachbearbeitung bekommt die Antwort
        frage(sachbearbeitung, Map.of("aktion", "FAQ", "parameter", Map.of("thema", anfragenBearbeiten)))
                .andExpect(jsonPath("$.bausteine[0].typ").value("text"))
                .andExpect(content().string(containsString("Anfrage ablehnen")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/reservierungen?status=ANGEFRAGT")));
    }

    // ---------- Gefuehrte Suche ----------

    @Test
    void gefuehrteSucheFragtSchrittFuerSchrittUndZeigtNurFreieMaschinen() throws Exception {
        frage(kunde, Map.of("aktion", "MASCHINE_SUCHEN"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]").value("Welche Art von Maschine suchen Sie?"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem(kategorieName)))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Alle Kategorien")));

        frage(kunde, suche(Map.of("kategorie", kategorieId.toString())))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("An welchem Standort")))
                .andExpect(jsonPath("$.vorschlaege[*].parameter.standort", hasItem(standortId.toString())));

        frage(kunde, suche(Map.of("kategorie", kategorieId.toString(), "standort", standortId.toString())))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Für welchen Zeitraum")))
                .andExpect(jsonPath("$.bausteine[1].typ").value("zeitraum"))
                .andExpect(jsonPath("$.bausteine[1].min").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.bausteine[1].parameter.kategorie").value(kategorieId.toString()))
                .andExpect(jsonPath("$.vorschlaege[0].parameter.von").value(LocalDate.now().toString()));

        frage(kunde, suche(Map.of("kategorie", kategorieId.toString(), "standort", standortId.toString(),
                        "von", VON.toString(), "bis", BIS.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("1 freie Maschine für")))
                .andExpect(jsonPath("$.bausteine[1].typ").value("karten"))
                .andExpect(jsonPath("$.bausteine[1].karten", hasSize(1)))
                .andExpect(jsonPath("$.bausteine[1].karten[0].titel").value("Freie Testmaschine"))
                // 3 Miettage x 80,00 EUR
                .andExpect(jsonPath("$.bausteine[1].karten[0].preis").value("240,00 €"))
                .andExpect(jsonPath("$.bausteine[1].karten[0].aktion.url").value(
                        "/reservieren?maschineId=" + freieMaschine + "&von=" + VON + "&bis=" + BIS))
                .andExpect(jsonPath("$.bausteine[1].karten[0].aktion.zusatz").value(": Freie Testmaschine"))
                .andExpect(content().string(not(containsString("Belegte Testmaschine"))))
                .andExpect(jsonPath("$.bausteine[2].links[0].url").value("/suche?kategorieId=" + kategorieId
                        + "&standortId=" + standortId + "&von=" + VON + "&bis=" + BIS));
    }

    @Test
    void ungueltigeAngabenFuehrenZuEinemHinweisStattZuEinemFehler() throws Exception {
        frage(kunde, suche(Map.of("kategorie", "abc")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].text", containsString("Diese Kategorie gibt es nicht")))
                .andExpect(jsonPath("$.bausteine[1].absaetze[0]").value("Welche Art von Maschine suchen Sie?"));
        frage(kunde, suche(Map.of("kategorie", "999999999", "standort", "-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[*].typ", hasItem("hinweis")));
        Map<String, String> filter = Map.of("kategorie", kategorieId.toString(), "standort", standortId.toString());
        frage(kunde, suche(mit(filter, "von", "2020-01-01", "bis", "2020-01-03")))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("nicht in der Vergangenheit")))
                .andExpect(jsonPath("$.bausteine[2].typ").value("zeitraum"));
        frage(kunde, suche(mit(filter, "von", BIS.toString(), "bis", VON.toString())))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("nicht vor dem ersten")));
        frage(kunde, suche(mit(filter, "von", "morgen", "bis", "+999999999-12-31")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"));
        frage(kunde, suche(mit(filter, "von", VON.toString(), "bis", VON.plusYears(3).toString())))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("zwei Jahre")));
        frage(kunde, Map.of("aktion", "FAQ", "parameter", Map.of("thema", "gibt-es-nicht")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].text", containsString("keine Antwort")));
    }

    // ---------- Freitext ----------

    @Test
    void freitextMitKategorieUndStandortStartetDieSucheVorausgefuellt() throws Exception {
        String standortName = "Chatteststadt" + kennung.replaceAll("[^a-z]", "x");
        frage(kunde, Map.of("text", "Hallo, ich brauche einen " + kategorieName + " in " + standortName + "!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Für welchen Zeitraum")))
                .andExpect(jsonPath("$.bausteine[1].parameter.kategorie").value(kategorieId.toString()))
                .andExpect(jsonPath("$.bausteine[1].parameter.standort").value(standortId.toString()));
    }

    @Test
    void freitextFindetDieHaeufigeFrageAuchMitTippfehler() throws Exception {
        frage(kunde, Map.of("text", "Wie kann ich eine Reservierung stronieren?"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Anfrage zurückziehen")));
        frage(kunde, Map.of("text", "Ich habe mein Passwort vergessen"))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/konto/passwort")));
    }

    @Test
    void unverstandenerFreitextBekommtHilfeStattEinesFehlers() throws Exception {
        frage(kunde, Map.of("text", "xyzzy plugh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("nicht verstanden")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Alle Themen")));
    }

    @Test
    void schadcodeWirdNichtZurueckgeschickt() throws Exception {
        frage(kunde, Map.of("text", "<script>alert('x')</script><img src=x onerror=alert(1)>"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script"))))
                .andExpect(content().string(not(containsString("onerror"))));
    }

    // ---------- Grenzen ----------

    @Test
    void zuLangeNachrichtWirdAbgelehnt() throws Exception {
        frage(kunde, Map.of("text", "a".repeat(ChatAnfrage.MAX_TEXT + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("höchstens 300 Zeichen")));
        frage(kunde, Map.of("text", "a".repeat(ChatAnfrage.MAX_TEXT)))
                .andExpect(status().isOk());
    }

    @Test
    void unlesbareAnfragenWerdenAbgelehnt() throws Exception {
        mvc.perform(post("/chat/nachricht").with(user(AngemeldeterBenutzer.von(kunde))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"aktion\":\"LOESCHEN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("ungültig")));
        mvc.perform(post("/chat/nachricht").with(user(AngemeldeterBenutzer.von(kunde))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"" + "x".repeat(5000) + "\"}"))
                .andExpect(status().is(413));
    }

    @Test
    void zuVieleNachrichtenInKurzerZeitWerdenGebremst() throws Exception {
        // Eigener Benutzer: Die Drossel zaehlt je Benutzername
        Benutzer eilig = benutzerRepository.save(new Benutzer(PRAEFIX + "eilig-" + kennung, HASH,
                Rolle.SACHBEARBEITUNG, null));
        for (int i = 0; i < 30; i++) {
            frage(eilig, Map.of("aktion", "START")).andExpect(status().isOk());
        }
        frage(eilig, Map.of("aktion", "START"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.detail", containsString("warten Sie eine Minute")));
        // Andere Benutzer sind nicht betroffen
        frage(kunde, Map.of("aktion", "START")).andExpect(status().isOk());
    }

    // ---------- Hilfen ----------

    private Long maschine(String inventarnummer, String bezeichnung) {
        return maschineService.anlegen(new MaschineRequest(inventarnummer, bezeichnung, kategorieId, standortId,
                "Testwerk", 2021, 100, 500, new BigDecimal("80.00"), null, MaschinenStatus.VERFUEGBAR)).id();
    }

    private ResultActions frage(Benutzer benutzer, Map<String, Object> anfrage) throws Exception {
        return mvc.perform(post("/chat/nachricht")
                .with(user(AngemeldeterBenutzer.von(benutzer)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(anfrage)));
    }

    private static Map<String, Object> suche(Map<String, String> parameter) {
        return Map.of("aktion", "MASCHINE_SUCHEN", "parameter", parameter);
    }

    private static Map<String, String> mit(Map<String, String> basis, String name1, String wert1, String name2,
            String wert2) {
        var parameter = new java.util.HashMap<>(basis);
        parameter.put(name1, wert1);
        parameter.put(name2, wert2);
        return parameter;
    }

    private String faqId(String frage) {
        return jdbc.queryForObject("SELECT id FROM chat_faq WHERE frage = ?", Long.class, frage).toString();
    }

    private int verweigerteZugriffe(Benutzer benutzer) {
        Integer anzahl = jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE benutzer = ? AND tabelle = 'chat' "
                + "AND aktion = 'ZUGRIFF_VERWEIGERT'", Integer.class, benutzer.getBenutzername());
        return anzahl == null ? 0 : anzahl;
    }
}
