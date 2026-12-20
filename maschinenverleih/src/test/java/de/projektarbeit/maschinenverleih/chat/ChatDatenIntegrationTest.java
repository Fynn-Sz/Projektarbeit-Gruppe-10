package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import de.projektarbeit.maschinenverleih.model.ChatHinweis;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.repository.ChatHinweisRepository;
import de.projektarbeit.maschinenverleih.repository.TicketRepository;
import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hilfe-Assistent Stufe 2 und 3 ueber die echte Schnittstelle: Preise, Maschinendaten, Reservierungsstatus,
 * offene Anfragen, Auswertung, Hinweise und Platzhalter - jeweils mit den Rechten der Rollen. Alles wird
 * zurueckgerollt; die sofort gespeicherten ZUGRIFF_VERWEIGERT-Eintraege entfernt {@link #auditAufraeumen()}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChatDatenIntegrationTest {

    private static final String PRAEFIX = "test-chatdaten-";
    private static final String HASH = new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt");
    private static final String EURO = " €";
    private static final LocalDate VON = LocalDate.now().plusDays(40);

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
    private ChatHinweisRepository hinweisRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private FaqKatalog faqKatalog;

    @Autowired
    private JdbcTemplate jdbc;

    private String kategorieName;
    private String standortName;
    private Long kategorieId;
    private Long kran;
    private Long walze;
    private Long eigeneAnfrage;
    private Long eigeneBuchung;
    private Long fremdeBuchung;
    private String fremderKunde;
    private Benutzer kunde;
    private Benutzer sachbearbeitung;
    private Benutzer buchhaltung;

    @BeforeEach
    void testdatenAnlegen() {
        faqKatalog.verwerfen();
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        String buchstaben = kennung.replaceAll("[^a-z]", "x");
        kategorieName = "Chatdatenkategorie" + buchstaben;
        standortName = "Chatdatenstadt" + buchstaben;
        kategorieId = kategorieService.anlegen(new KategorieRequest(kategorieName)).id();
        Long standortId = standortService.anlegen(new StandortRequest(standortName, "Testweg 1", "33602", standortName)).id();
        kran = maschine("CK-" + kennung, "Chatpreis Testkran", standortId, "80.00");
        walze = maschine("CW-" + kennung, "Chatpreis Testwalze", standortId, "50.00");

        Long kundeId = kunde("KD-" + kennung, "Dora");
        Long fremdeKundeId = kunde("KF-" + kennung, "Fritz");
        fremderKunde = kundeService.lade(fremdeKundeId).getAnzeigename();
        eigeneAnfrage = reservierungService.anfragen(new ReservierungRequest(kundeId, kran, VON, VON.plusDays(2))).id();
        eigeneBuchung = reservierungService.reservieren(new ReservierungRequest(kundeId, walze, VON, VON.plusDays(4))).id();
        fremdeBuchung = reservierungService.reservieren(new ReservierungRequest(fremdeKundeId, kran, VON.plusDays(10),
                VON.plusDays(11))).id();

        kunde = benutzerRepository.save(new Benutzer(PRAEFIX + "kunde-" + kennung, HASH, Rolle.KUNDE,
                kundeService.lade(kundeId)));
        sachbearbeitung = benutzerRepository.save(new Benutzer(PRAEFIX + "sb-" + kennung, HASH, Rolle.SACHBEARBEITUNG, null));
        buchhaltung = benutzerRepository.save(new Benutzer(PRAEFIX + "bh-" + kennung, HASH, Rolle.BUCHHALTUNG, null));
    }

    @AfterTransaction
    void auditAufraeumen() {
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE ?", PRAEFIX + "%");
        faqKatalog.verwerfen();
    }

    // ---------- Start ----------

    @Test
    void startvorschlaegeJeRolle() throws Exception {
        frage(kunde, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Meine Reservierungen")))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Offene Anfragen"))))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Auswertung"))));
        frage(sachbearbeitung, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Offene Anfragen")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Auswertung")))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Meine Reservierungen"))));
        frage(buchhaltung, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Auswertung")))
                .andExpect(jsonPath("$.vorschlaege[*].text", not(hasItem("Offene Anfragen"))));
    }

    @Test
    void befristeteHinweiseErscheinenNurImZeitraum() throws Exception {
        hinweis("Heute ist Inventur – keine Abholung.", LocalDate.now(), LocalDate.now().plusDays(1));
        hinweis("Abgelaufener Hinweis", LocalDate.now().minusDays(5), LocalDate.now().minusDays(1));
        hinweis("Kuenftiger Hinweis", LocalDate.now().plusDays(3), LocalDate.now().plusDays(4));
        frage(kunde, Map.of("aktion", "START"))
                .andExpect(jsonPath("$.bausteine[*].text", hasItem("Heute ist Inventur – keine Abholung.")))
                .andExpect(content().string(not(containsString("Abgelaufener Hinweis"))))
                .andExpect(content().string(not(containsString("Kuenftiger Hinweis"))));
        // Beim Dank nicht noch einmal
        frage(kunde, Map.of("text", "Danke!"))
                .andExpect(content().string(not(containsString("Inventur"))));
    }

    // ---------- Preis ----------

    @Test
    void preisFuerEineMaschineUndDauer() throws Exception {
        frage(kunde, Map.of("aktion", "PREIS", "parameter", Map.of("maschine", kran.toString(), "tage", "3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]",
                        containsString("3 Tage × 80,00" + EURO + " = 240,00" + EURO + " netto")))
                .andExpect(jsonPath("$.bausteine[1].karten[0].preis").value("240,00" + EURO))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Verfügbarkeit prüfen")));
        // Freitext mit Maschinenname und Dauer
        frage(kunde, Map.of("text", "Was kostet der Testkran für 3 Tage?"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("240,00" + EURO)));
    }

    @Test
    void preisFuerEineKategorieZeigtDieSpanne() throws Exception {
        frage(kunde, Map.of("aktion", "PREIS", "parameter", Map.of("kategorie", kategorieId.toString(), "tage", "2")))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]",
                        containsString("zwischen 50,00" + EURO + " und 80,00" + EURO)))
                .andExpect(jsonPath("$.bausteine[1].karten", hasSize(2)))
                // guenstigste zuerst
                .andExpect(jsonPath("$.bausteine[1].karten[0].preis").value("100,00" + EURO));
        // Ohne Dauer fragt der Assistent nach
        frage(kunde, Map.of("aktion", "PREIS", "parameter", Map.of("kategorie", kategorieId.toString())))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Für wie viele Miettage")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("7 Tage")));
    }

    // ---------- Maschinendaten ----------

    @Test
    void maschinendatenKundenOhneBetriebsinterna() throws Exception {
        frage(kunde, Map.of("aktion", "MASCHINEN_INFO", "parameter", Map.of("maschine", kran.toString())))
                .andExpect(jsonPath("$.bausteine[1].punkte", hasItem("Baujahr: 2021")))
                .andExpect(jsonPath("$.bausteine[1].punkte", hasItem("Tagesmietpreis: 80,00" + EURO + " netto")))
                .andExpect(content().string(not(containsString("Betriebsstunden"))))
                .andExpect(content().string(not(containsString("/bearbeiten"))));
        frage(sachbearbeitung, Map.of("aktion", "MASCHINEN_INFO", "parameter", Map.of("maschine", kran.toString())))
                .andExpect(jsonPath("$.bausteine[1].punkte", hasItem("Betriebsstunden: 100")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/maschinen/" + kran + "/bearbeiten")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/maschinen/" + kran + "/historie")));
    }

    // ---------- Reservierungsstatus ----------

    @Test
    void kundeSiehtDieEigenenReservierungen() throws Exception {
        frage(kunde, Map.of("aktion", "RESERVIERUNGEN"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]")
                        .value("Sie haben 1 offene Anfrage und 1 bestätigte Reservierung."))
                .andExpect(jsonPath("$.bausteine[1].karten", hasSize(2)))
                .andExpect(jsonPath("$.bausteine[1].karten[*].titel", hasItem("Nr. " + eigeneAnfrage + " · Chatpreis Testkran")))
                .andExpect(jsonPath("$.bausteine[1].karten[*].aktion.url", hasItem("/reservierungen/" + eigeneBuchung)))
                .andExpect(content().string(not(containsString("Nr. " + fremdeBuchung + " "))))
                // Kunden sehen keinen Kundennamen
                .andExpect(content().string(not(containsString("Kunde: "))));
        frage(kunde, Map.of("text", "Ist meine Anfrage schon bestätigt?"))
                .andExpect(jsonPath("$.bausteine[1].karten", hasSize(2)));
    }

    @Test
    void fremdeReservierungIstFuerKundenWieNichtVorhandenUndWirdProtokolliert() throws Exception {
        String keineAuskunft = "Unter Ihren Reservierungen finde ich keine mit dieser Nummer.";
        frage(kunde, Map.of("aktion", "RESERVIERUNGEN", "parameter", Map.of("nummer", fremdeBuchung.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"))
                .andExpect(jsonPath("$.bausteine[0].text", startsWith(keineAuskunft)))
                .andExpect(content().string(not(containsString(fremderKunde))));
        assertThat(verweigerteZugriffe(kunde)).isEqualTo(1);
        // Nicht vorhanden: dieselbe Antwort und ebenfalls protokolliert - so verraet die Nummer nichts
        frage(kunde, Map.of("aktion", "RESERVIERUNGEN", "parameter", Map.of("nummer", "999999999")))
                .andExpect(jsonPath("$.bausteine[0].text", startsWith(keineAuskunft)));
        // Freitext ist kein manipulierter Knopf: gleiche Antwort, aber kein weiterer Audit-Eintrag
        frage(kunde, Map.of("text", "Status von #" + fremdeBuchung))
                .andExpect(jsonPath("$.bausteine[0].text", startsWith(keineAuskunft)));
        assertThat(verweigerteZugriffe(kunde)).isEqualTo(2);
        // Die eigene Nummer geht
        frage(kunde, Map.of("text", "Status von #" + eigeneAnfrage))
                .andExpect(jsonPath("$.bausteine[0].karten[0].merkmale",
                        hasItem("Status: Angefragt – wartet auf Bestätigung")));
    }

    @Test
    void mitarbeiterSehenJedeReservierungUeberDieNummer() throws Exception {
        frage(sachbearbeitung, Map.of("text", "Ist Reservierung #" + fremdeBuchung + " bestätigt?"))
                .andExpect(jsonPath("$.bausteine[0].karten[0].titel").value("Nr. " + fremdeBuchung + " · Chatpreis Testkran"))
                .andExpect(jsonPath("$.bausteine[0].karten[0].merkmale", hasItem("Kunde: " + fremderKunde)))
                .andExpect(jsonPath("$.bausteine[0].karten[0].merkmale", hasItem("Status: Bestätigt")));
        frage(sachbearbeitung, Map.of("aktion", "RESERVIERUNGEN", "parameter", Map.of("nummer", "999999999")))
                .andExpect(jsonPath("$.bausteine[0].text").value("Eine Reservierung mit der Nummer 999999999 gibt es nicht."));
        assertThat(verweigerteZugriffe(sachbearbeitung)).isZero();
    }

    // ---------- Offene Anfragen ----------

    @Test
    void offeneAnfragenNurFuerMitarbeiter() throws Exception {
        long offen = jdbc.queryForObject("SELECT count(*) FROM reservierung WHERE status = 'ANGEFRAGT'", Long.class);
        frage(sachbearbeitung, Map.of("aktion", "OFFENE_ANFRAGEN"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString(offen == 1
                        ? "wartet 1 Anfrage" : "warten " + offen + " Anfragen")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/reservierungen?status=ANGEFRAGT")))
                .andExpect(content().string(containsString("der Hilfe-Assistent selbst ändert nichts")));
        // Buchhaltung sieht die Liste, entscheidet aber nicht
        frage(buchhaltung, Map.of("text", "Wie viele offene Anfragen gibt es?"))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/reservierungen?status=ANGEFRAGT")))
                .andExpect(content().string(not(containsString("ändert nichts"))));
        frage(kunde, Map.of("aktion", "OFFENE_ANFRAGEN"))
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"))
                .andExpect(content().string(not(containsString("/reservierungen?status=ANGEFRAGT"))));
        assertThat(verweigerteZugriffe(kunde)).isEqualTo(1);
    }

    // ---------- Auswertung ----------

    @Test
    void auswertungAlsTabelleUmsatzNurMitAbrechnungsrecht() throws Exception {
        LocalDate von = VON.withDayOfMonth(1);
        LocalDate bis = von.plusMonths(2).minusDays(1);
        Map<String, Object> anfrage = Map.of("aktion", "AUSWERTUNG", "parameter",
                Map.of("von", von.toString(), "bis", bis.toString(), "gruppe", "MONAT"));
        frage(buchhaltung, anfrage)
                .andExpect(jsonPath("$.bausteine[1].typ").value("tabelle"))
                .andExpect(jsonPath("$.bausteine[1].spalten[3]").value("Umsatz netto"))
                .andExpect(jsonPath("$.bausteine[1].zeilen", hasSize(2)))
                .andExpect(jsonPath("$.bausteine[1].summe[0]").value("Summe"))
                .andExpect(jsonPath("$.bausteine[2].links[0].url").value("/auswertung/export?von=" + von + "&bis=" + bis
                        + "&gruppe=MONAT&status=BESTAETIGT"))
                .andExpect(jsonPath("$.bausteine[2].links[0].download").value(true))
                .andExpect(jsonPath("$.bausteine[2].links[*].url", hasItem("/abrechnung?von=" + von + "&bis=" + bis)));
        frage(sachbearbeitung, anfrage)
                .andExpect(jsonPath("$.bausteine[1].spalten", hasSize(3)))
                .andExpect(content().string(not(containsString("Umsatz netto"))))
                .andExpect(content().string(containsString("nur Benutzern mit Zugriff auf die Abrechnung")))
                .andExpect(content().string(not(containsString("/abrechnung?"))));
        frage(kunde, anfrage)
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"))
                .andExpect(content().string(not(containsString("tabelle"))));
        assertThat(verweigerteZugriffe(kunde)).isEqualTo(1);
    }

    @Test
    void auswertungFragtNachZeitraumUndGliederung() throws Exception {
        frage(buchhaltung, Map.of("aktion", "AUSWERTUNG"))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Für welchen Zeitraum")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Dieses Jahr (" + LocalDate.now().getYear() + ")")));
        frage(buchhaltung, Map.of("aktion", "AUSWERTUNG", "parameter", Map.of("von", "2026-01-01", "bis", "2026-12-31")))
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]", containsString("Wie soll ich die Zahlen gliedern?")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Pro Monat")))
                .andExpect(jsonPath("$.vorschlaege[*].text", hasItem("Nur Gesamtsumme")));
        frage(buchhaltung, Map.of("aktion", "AUSWERTUNG", "parameter", Map.of("von", "2026-05-01", "bis", "2026-01-01",
                        "gruppe", "MONAT")))
                .andExpect(jsonPath("$.bausteine[0].text").value("Das Ende des Zeitraums darf nicht vor dem Anfang liegen."));
        frage(buchhaltung, Map.of("aktion", "AUSWERTUNG", "parameter", Map.of("von", "2024-01-01", "bis", "2026-12-31",
                        "gruppe", "MONAT")))
                .andExpect(jsonPath("$.bausteine[0].text", containsString("höchstens 366 Tage")));
    }

    @Test
    void auswertungAusFreitext() throws Exception {
        frage(sachbearbeitung, Map.of("text", "Ich brauche eine Auswertung der Buchungen aus dem Jahr 2026 mit "
                        + "Untergliederung für jeden Monat"))
                .andExpect(jsonPath("$.bausteine[1].typ").value("tabelle"))
                .andExpect(jsonPath("$.bausteine[1].zeilen", hasSize(12)))
                .andExpect(jsonPath("$.bausteine[1].zeilen[0][0]").value("Januar 2026"))
                .andExpect(jsonPath("$.bausteine[1].zeilen[11][0]").value("Dezember 2026"));
    }

    // ---------- Platzhalter ----------

    @Test
    void platzhalterZeigenDenAktuellenStand() throws Exception {
        frage(kunde, Map.of("text", "Welche Maschinen und Standorte gibt es?"))
                .andExpect(content().string(containsString(kategorieName)))
                .andExpect(content().string(containsString(standortName)))
                .andExpect(content().string(not(containsString("{kategorien}"))))
                .andExpect(content().string(not(containsString("{anzahl_maschinen}"))));
        frage(kunde, Map.of("text", "Welche Maschinen sind neu?"))
                .andExpect(content().string(containsString("Chatpreis Testkran (" + kategorieName + ", " + standortName + ")")));
    }

    @Test
    void themenZeigenBeispieleJeRolle() throws Exception {
        frage(kunde, Map.of("aktion", "THEMEN"))
                .andExpect(jsonPath("$.bausteine[1].punkte", hasItem("„Ist meine Anfrage bestätigt?“")))
                .andExpect(content().string(not(containsString("offene Anfragen gibt es"))));
        frage(buchhaltung, Map.of("aktion", "THEMEN"))
                .andExpect(jsonPath("$.bausteine[1].punkte", hasItem("„Umsatz 2026 pro Monat“")))
                .andExpect(content().string(not(containsString("Ich suche einen Bagger"))));
    }

    // ---------- Ticketsystem im Hilfe-Assistenten (US 17, Teil F) ----------

    @Test
    void ticketMeldenVerlinktAufVorausgefuellteFormulareUndAendertNichts() throws Exception {
        long anzahlVorher = ticketRepository.count();

        frage(kunde, Map.of("text", "Der Testkran funktioniert nicht"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[0].absaetze[0]")
                        .value("Ich lege selbst nichts an – über diese Links melden Sie Ihr Anliegen:"))
                .andExpect(jsonPath("$.bausteine[1].links[*].url",
                        hasItem("/tickets/neu?typ=STOERUNG&kanal=ASSISTENT")))
                .andExpect(jsonPath("$.bausteine[1].links", hasSize(5)));

        frage(sachbearbeitung, Map.of("aktion", "TICKET_MELDEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[1].links[0].url").value("/tickets/neu"));

        // Buchhaltung: manipulierte Schaltflaeche wird abgelehnt und protokolliert
        frage(buchhaltung, Map.of("aktion", "TICKET_MELDEN"))
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"));
        assertThat(verweigerteZugriffe(buchhaltung)).isEqualTo(1);
        assertThat(ticketRepository.count()).isEqualTo(anzahlVorher);
    }

    @Test
    void ticketStatusJeRolleUndUnklarMitTicketLinkFuerKunden() throws Exception {
        var eigenesTicket = ticketRepository.save(new Ticket(TicketTyp.STOERUNG, TicketPrioritaet.KRITISCH,
                TicketKanal.PORTAL, "Hydraulik verliert Oel", "Beschreibung",
                kunde.getKunde(), null, null, kunde));
        eigenesTicket.uebernehmen(sachbearbeitung, java.time.LocalDateTime.now());
        ticketRepository.save(eigenesTicket);

        // Kunde sieht sein offenes Anliegen, aber weder Mitarbeiternamen noch Prioritaet
        frage(kunde, Map.of("text", "Stand meines Anliegens"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bausteine[1].karten[0].titel")
                        .value("Anliegen Nr. " + eigenesTicket.getId() + " · Hydraulik verliert Oel"))
                .andExpect(jsonPath("$.bausteine[1].karten[0].aktion.url")
                        .value("/tickets/" + eigenesTicket.getId()))
                .andExpect(content().string(not(containsString(sachbearbeitung.getBenutzername()))))
                .andExpect(content().string(not(containsString("Kritisch"))));

        // Sachbearbeitung sieht die offenen Tickets und den Hinweis, dass der Assistent nichts aendert
        frage(sachbearbeitung, Map.of("text", "Wie viele offene Tickets gibt es?"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ticket Nr. " + eigenesTicket.getId())))
                .andExpect(content().string(containsString("der Hilfe-Assistent selbst ändert nichts")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/tickets")));

        // Buchhaltung hat keinen Zugriff auf Tickets
        frage(buchhaltung, Map.of("aktion", "TICKETS"))
                .andExpect(jsonPath("$.bausteine[0].typ").value("hinweis"));
        assertThat(verweigerteZugriffe(buchhaltung)).isEqualTo(1);

        // Bei UNKLAR bekommt der Kunde zusaetzlich den Link auf das Meldeformular
        frage(kunde, Map.of("text", "xyzzy plugh"))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/tickets/neu?kanal=ASSISTENT")))
                .andExpect(jsonPath("$.bausteine[*].links[*].url", hasItem("/impressum")));
        frage(buchhaltung, Map.of("text", "xyzzy plugh"))
                .andExpect(content().string(not(containsString("/tickets/neu"))));
    }

    // ---------- Hilfen ----------

    private Long maschine(String inventarnummer, String bezeichnung, Long standortId, String preis) {
        return maschineService.anlegen(new MaschineRequest(inventarnummer, bezeichnung, kategorieId, standortId,
                "Testwerk", 2021, 100, 500, new BigDecimal(preis), null, MaschinenStatus.VERFUEGBAR)).id();
    }

    private Long kunde(String nummer, String vorname) {
        return kundeService.anlegen(new KundeRequest(nummer, Kundentyp.PRIVAT, null, null, vorname, "Chatdaten",
                nummer.toLowerCase() + "@chatdaten.example", null, "Teststr. 1", "33602", "Bielefeld", null, null,
                null)).id();
    }

    private void hinweis(String text, LocalDate von, LocalDate bis) {
        var hinweis = new ChatHinweis();
        hinweis.setText(text);
        hinweis.setGueltigVon(von);
        hinweis.setGueltigBis(bis);
        hinweisRepository.save(hinweis);
    }

    private ResultActions frage(Benutzer benutzer, Map<String, Object> anfrage) throws Exception {
        return mvc.perform(post("/chat/nachricht")
                .with(user(AngemeldeterBenutzer.von(benutzer)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(anfrage)));
    }

    private int verweigerteZugriffe(Benutzer benutzer) {
        Integer anzahl = jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE benutzer = ? AND tabelle = 'chat' "
                + "AND aktion = 'ZUGRIFF_VERWEIGERT'", Integer.class, benutzer.getBenutzername());
        return anzahl == null ? 0 : anzahl;
    }
}
