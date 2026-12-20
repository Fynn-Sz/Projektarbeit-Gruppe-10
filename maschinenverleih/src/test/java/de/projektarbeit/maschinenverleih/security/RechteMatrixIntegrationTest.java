package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.repository.TicketRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Die komplette Rechte-Matrix von aussen geprueft: JEDE Rolle gegen JEDEN Bereich - mit echter Security-Filterkette
 * (MockMvc) und echter Datenbank. Die Tabelle unten ist zugleich die Dokumentation, wer was darf:
 * Eine Zeile je Adresse, eine Spalte je Rolle, erwarteter HTTP-Status (200 = erlaubt, 403 = verweigert).
 * <p>
 * Jeder Test laeuft in einer Transaktion, die am Ende zurueckgerollt wird. Verweigerte Zugriffe werden bewusst in
 * eigener Transaktion protokolliert (REQUIRES_NEW) - diese Audit-Eintraege entfernt {@link #auditAufraeumen()}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RechteMatrixIntegrationTest {

    private static final String PRAEFIX = "test-matrix-";

    // Weit in der Zukunft, damit keine echte Reservierung im Weg ist
    private static final LocalDate VON = LocalDate.now().plusYears(7);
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
    private TicketRepository ticketRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private final Map<Rolle, Benutzer> konten = new EnumMap<>(Rolle.class);
    private KundeResponse kundendatenA;
    private KundeResponse kundendatenB;
    private Long maschineId;
    private ReservierungResponse reservierungA;
    private ReservierungResponse reservierungB;
    private Long ticketBId;

    @BeforeEach
    void testdatenAnlegen() {
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        kundendatenA = kunde("MXA-" + kennung, "Anton", "a-" + kennung + "@matrixtest.example");
        kundendatenB = kunde("MXB-" + kennung, "Berta", "b-" + kennung + "@matrixtest.example");
        maschineId = maschineService.anlegen(new MaschineRequest("MX-" + kennung, "Matrixtest-Bagger",
                kategorieService.alle().getFirst().id(), standortService.alle().getFirst().id(), "Testwerk", 2022, 100,
                500, new BigDecimal("50.00"), null, MaschinenStatus.VERFUEGBAR)).id();
        reservierungA = reservierungService.reservieren(new ReservierungRequest(kundendatenA.id(), maschineId, VON, BIS));
        reservierungB = reservierungService.reservieren(
                new ReservierungRequest(kundendatenB.id(), maschineId, VON.plusDays(10), BIS.plusDays(10)));

        for (Rolle rolle : Rolle.values()) {
            var kunde = rolle.brauchtKunde() ? kundeService.lade(kundendatenA.id()) : null;
            konten.put(rolle, benutzerRepository.save(
                    new Benutzer(PRAEFIX + rolle.name().toLowerCase() + "-" + kennung, HASH, rolle, kunde)));
        }
        // Ticket von Kunde B: fuer Mitarbeiter sichtbar, fuer Kunde A und die Buchhaltung verboten (403 + Audit)
        ticketBId = ticketRepository.save(new Ticket(TicketTyp.STOERUNG, TicketPrioritaet.NORMAL, TicketKanal.TELEFON,
                "Matrixtest-Ticket B", "Beschreibung zu Ticket B",
                kundeService.lade(kundendatenB.id()), null, null, konten.get(Rolle.SACHBEARBEITUNG))).getId();
    }

    /** Laeuft nach dem Zurueckrollen: entfernt die bewusst sofort gespeicherten ZUGRIFF_VERWEIGERT-Eintraege. */
    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
    }

    private KundeResponse kunde(String kundennummer, String vorname, String email) {
        return kundeService.anlegen(new KundeRequest(kundennummer, Kundentyp.PRIVAT, null, null, vorname,
                "Matrixtest", email, null, "Teststr. 1", "33602", "Bielefeld", null, null, null));
    }

    private RequestPostProcessor als(Rolle rolle) {
        return user(AngemeldeterBenutzer.von(konten.get(rolle)));
    }

    private int verweigert(Rolle rolle) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE benutzer = ? AND aktion = 'ZUGRIFF_VERWEIGERT'",
                Integer.class, konten.get(rolle).getBenutzername());
    }

    // ---------- Die Matrix ----------

    /**
     * {reservierung} gehoert Kunde B - der Kunde in der Matrix ist Kunde A und darf sie deshalb nicht sehen.
     * {maschine} ist die Testmaschine.
     */
    @ParameterizedTest(name = "{0}: Admin {1}, Sachbearbeitung {2}, Buchhaltung {3}, Kunde {4}")
    @CsvSource(delimiter = '|', textBlock = """
            # Adresse                                   | Admin | Sachb. | Buchh. | Kunde
            /                                           | 200   | 200    | 200    | 200
            /konto/passwort                             | 200   | 200    | 200    | 200
            /suche                                      | 200   | 200    | 403    | 200
            /reservierungen                             | 200   | 200    | 200    | 200
            /reservierungen/{reservierung}              | 200   | 200    | 200    | 403
            /maschinen                                  | 200   | 200    | 200    | 403
            /maschinen/neu                              | 200   | 200    | 403    | 403
            /maschinen/import                           | 200   | 200    | 403    | 403
            /maschinen/{maschine}/bearbeiten            | 200   | 200    | 403    | 403
            /maschinen/{maschine}/historie              | 200   | 200    | 403    | 403
            /kunden                                     | 200   | 200    | 200    | 403
            /kunden/neu                                 | 200   | 200    | 403    | 403
            /kunden/import                              | 200   | 200    | 403    | 403
            /vorlagen/Maschinen_Import_Vorlage.xlsx     | 200   | 200    | 403    | 403
            /abrechnung                                 | 200   | 403    | 200    | 403
            /auswertung/export?von=2026-01-01&bis=2026-12-31&gruppe=MONAT | 200 | 200 | 200 | 403
            /assistent                                  | 200   | 200    | 403    | 403
            /assistent/fragen/neu                       | 200   | 200    | 403    | 403
            /assistent/hinweise/neu                     | 200   | 200    | 403    | 403
            /assistent/begriffe/neu                     | 200   | 200    | 403    | 403
            /benutzer                                   | 200   | 403    | 403    | 403
            /benutzer/neu                               | 200   | 403    | 403    | 403
            /api/maschinen                              | 200   | 403    | 403    | 403
            /v3/api-docs                                | 200   | 403    | 403    | 403
            /meine-daten                                | 403   | 403    | 403    | 200
            /tickets                                              | 200 | 200 | 403 | 200
            /tickets/neu                                          | 200 | 200 | 403 | 200
            /tickets/neu?typ=STOERUNG                             | 200 | 200 | 403 | 200
            /tickets/neu?typ=STOERUNG&reservierung={reservierung} | 200 | 200 | 403 | 403
            /tickets/neu?typ=WERKSTATT&maschine={maschine}        | 200 | 200 | 403 | 403
            /tickets/{ticket}                                     | 200 | 200 | 403 | 403
            """)
    void rechteMatrix(String adresse, int admin, int sachbearbeitung, int buchhaltung, int kunde) throws Exception {
        String url = adresse.replace("{reservierung}", reservierungB.id().toString())
                .replace("{maschine}", maschineId.toString())
                .replace("{ticket}", ticketBId.toString());
        Map<Rolle, Integer> erwartet = Map.of(Rolle.ADMINISTRATOR, admin, Rolle.SACHBEARBEITUNG, sachbearbeitung,
                Rolle.BUCHHALTUNG, buchhaltung, Rolle.KUNDE, kunde);
        for (Rolle rolle : Rolle.values()) {
            int status = mvc.perform(get(url).with(als(rolle))).andReturn().getResponse().getStatus();
            assertThat(status).as("GET %s als %s", url, rolle).isEqualTo(erwartet.get(rolle));
            // Jede Ablehnung steht im Audit-Log
            assertThat(verweigert(rolle)).as("Audit-Eintraege %s", rolle).isEqualTo(erwartet.get(rolle) == 403 ? 1 : 0);
            jdbc.update("DELETE FROM audit_log WHERE benutzer = ?", konten.get(rolle).getBenutzername());
        }
    }

    // ---------- Buchhaltung: sieht alles, aendert nichts ----------

    @Test
    void buchhaltungKannNichtsAendernAuchNichtMitVonHandGebautenAnfragen() throws Exception {
        // Stornieren einer fremden Reservierung (gueltiges CSRF-Token)
        mvc.perform(post("/reservierungen/" + reservierungB.id() + "/stornieren").with(als(Rolle.BUCHHALTUNG)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(reservierungService.finde(reservierungB.id()).status().name()).isEqualTo("BESTAETIGT");
        // Reservieren
        mvc.perform(post("/reservieren").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("maschineId", maschineId.toString()).param("kundeId", kundendatenA.id().toString())
                        .param("von", VON.plusDays(30).toString()).param("bis", VON.plusDays(31).toString()))
                .andExpect(status().isForbidden());
        // Maschine anlegen, Maschine loeschen, Kunde aendern
        mvc.perform(post("/maschinen").with(als(Rolle.BUCHHALTUNG)).with(csrf()).param("bezeichnung", "Fremdbagger"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/maschinen/" + maschineId + "/loeschen").with(als(Rolle.BUCHHALTUNG)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/kunden/" + kundendatenA.id()).with(als(Rolle.BUCHHALTUNG)).with(csrf()).param("vorname", "X"))
                .andExpect(status().isForbidden());

        assertThat(reservierungService.alle(kundendatenA.id())).extracting(ReservierungResponse::id)
                .containsExactly(reservierungA.id());
        assertThat(maschineService.finde(maschineId).bezeichnung()).isEqualTo("Matrixtest-Bagger");
        assertThat(verweigert(Rolle.BUCHHALTUNG)).isEqualTo(5);
    }

    @Test
    void buchhaltungKannKeineTicketPostAnfragenAusfuehren() throws Exception {
        long anzahlTicketsVorher = ticketRepository.count();

        mvc.perform(post("/tickets").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("typ", "STOERUNG").param("kundeId", kundendatenB.id().toString())
                        .param("betreff", "Versuch").param("beschreibung", "Versuch"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/antwort").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("text", "Versuch"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/wiedereroeffnen").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("grund", "Versuch"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/notiz").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("text", "Interne Notiz"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/uebernehmen").with(als(Rolle.BUCHHALTUNG)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/zuweisen").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("bearbeiterId", konten.get(Rolle.SACHBEARBEITUNG).getId().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/prioritaet").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("prioritaet", "KRITISCH"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/loesen").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("loesung", "Gelöst"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tickets/" + ticketBId + "/schliessen").with(als(Rolle.BUCHHALTUNG)).with(csrf())
                        .param("abschlussgrund", "Geschlossen"))
                .andExpect(status().isForbidden());

        var unveraendert = ticketRepository.findById(ticketBId).orElseThrow();
        assertThat(ticketRepository.count()).isEqualTo(anzahlTicketsVorher);
        assertThat(unveraendert.getStatus().name()).isEqualTo("NEU");
        assertThat(unveraendert.getPrioritaet()).isEqualTo(TicketPrioritaet.NORMAL);
        assertThat(unveraendert.getZustaendig()).isNull();
        assertThat(verweigert(Rolle.BUCHHALTUNG)).isEqualTo(9);
    }

    @Test
    void buchhaltungSiehtAlleReservierungenAberKeineAenderungsknoepfe() throws Exception {
        mvc.perform(get("/reservierungen").with(als(Rolle.BUCHHALTUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/reservierungen/" + reservierungA.id() + "\"")))
                .andExpect(content().string(containsString("/reservierungen/" + reservierungB.id() + "\"")))
                .andExpect(content().string(containsString("filter-kunde")))
                .andExpect(content().string(not(containsString("/stornieren"))))
                .andExpect(content().string(not(containsString("Neue Reservierung"))));
        mvc.perform(get("/reservierungen/" + reservierungA.id()).with(als(Rolle.BUCHHALTUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/stornieren"))))
                .andExpect(content().string(not(containsString("Weitere Maschine suchen"))));
        mvc.perform(get("/maschinen").with(als(Rolle.BUCHHALTUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Matrixtest-Bagger")))
                .andExpect(content().string(not(containsString("Maschine anlegen"))))
                .andExpect(content().string(not(containsString("/bearbeiten"))))
                .andExpect(content().string(not(containsString("/loeschen"))))
                .andExpect(content().string(not(containsString("/historie"))));
        mvc.perform(get("/kunden").with(als(Rolle.BUCHHALTUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(kundendatenA.kundennummer())))
                .andExpect(content().string(not(containsString("Kunde anlegen"))))
                .andExpect(content().string(not(containsString("/bearbeiten"))));
    }

    @Test
    void startseiteUndNavigationDerBuchhaltung() throws Exception {
        mvc.perform(get("/").with(als(Rolle.BUCHHALTUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/abrechnung\"")))
                .andExpect(content().string(containsString("href=\"/maschinen\"")))
                .andExpect(content().string(containsString("href=\"/kunden\"")))
                .andExpect(content().string(containsString("Alle Reservierungen")))
                .andExpect(content().string(containsString("(Buchhaltung)")))
                .andExpect(content().string(not(containsString("href=\"/suche\""))))
                .andExpect(content().string(not(containsString("action=\"/suche\""))))
                .andExpect(content().string(not(containsString("href=\"/benutzer\""))))
                .andExpect(content().string(not(containsString("href=\"/maschinen/neu\""))))
                .andExpect(content().string(not(containsString("href=\"/maschinen/import\""))))
                .andExpect(content().string(not(containsString("swagger-ui.html"))))
                .andExpect(content().string(not(containsString("href=\"/vorlagen/"))));
    }

    // ---------- Sachbearbeitung: Tagesgeschaeft, aber keine Benutzer, keine API, keine Abrechnung ----------

    @Test
    void sachbearbeitungBuchtFuerJedenKundenUndStorniertJedeReservierung() throws Exception {
        LocalDate von = VON.plusDays(40);
        var ergebnis = mvc.perform(post("/reservieren").with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("maschineId", maschineId.toString()).param("kundeId", kundendatenB.id().toString())
                        .param("von", von.toString()).param("bis", von.plusDays(1).toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String ziel = ergebnis.getResponse().getRedirectedUrl();
        var neu = reservierungService.finde(Long.valueOf(ziel.substring("/reservierungen/".length())));
        assertThat(neu.kundeId()).isEqualTo(kundendatenB.id());

        mvc.perform(post("/reservierungen/" + reservierungA.id() + "/stornieren").with(als(Rolle.SACHBEARBEITUNG)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(reservierungService.finde(reservierungA.id()).status().name()).isEqualTo("STORNIERT");
        assertThat(verweigert(Rolle.SACHBEARBEITUNG)).isZero();
    }

    @Test
    void sachbearbeitungKannSichNichtSelbstZumAdministratorMachen() throws Exception {
        Benutzer ich = konten.get(Rolle.SACHBEARBEITUNG);
        mvc.perform(post("/benutzer/" + ich.getId()).with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("rolle", "ADMINISTRATOR"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/benutzer").with(als(Rolle.SACHBEARBEITUNG)).with(csrf())
                        .param("benutzername", PRAEFIX + "eingeschleust").param("rolle", "ADMINISTRATOR")
                        .param("passwort", "langes-Passwort-123").param("passwortWiederholung", "langes-Passwort-123"))
                .andExpect(status().isForbidden());

        assertThat(benutzerRepository.findById(ich.getId()).orElseThrow().getRolle()).isEqualTo(Rolle.SACHBEARBEITUNG);
        assertThat(benutzerRepository.existsByBenutzernameIgnoreCase(PRAEFIX + "eingeschleust")).isFalse();
    }

    @Test
    void startseiteUndNavigationDerSachbearbeitung() throws Exception {
        mvc.perform(get("/").with(als(Rolle.SACHBEARBEITUNG)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/suche\"")))
                .andExpect(content().string(containsString("href=\"/maschinen/neu\"")))
                .andExpect(content().string(containsString("href=\"/maschinen/import\"")))
                .andExpect(content().string(containsString("href=\"/kunden\"")))
                .andExpect(content().string(containsString("href=\"/vorlagen/Maschinen_Import_Vorlage.xlsx\"")))
                .andExpect(content().string(containsString("(Sachbearbeitung)")))
                .andExpect(content().string(not(containsString("href=\"/benutzer\""))))
                .andExpect(content().string(not(containsString("href=\"/abrechnung\""))))
                .andExpect(content().string(not(containsString("swagger-ui.html"))))
                .andExpect(content().string(not(containsString("href=\"/meine-daten\""))));
    }

    @Test
    void benutzerformularBietetAlleVierRollenMitBeschreibung() throws Exception {
        var antwort = mvc.perform(get("/benutzer/neu").with(als(Rolle.ADMINISTRATOR)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (Rolle rolle : Rolle.values()) {
            // Auswahl in der Liste und Erklaerung im Hinweis darunter
            assertThat(antwort).contains("value=\"" + rolle.name() + "\"", rolle.getBezeichnung() + ":");
        }
    }
}
