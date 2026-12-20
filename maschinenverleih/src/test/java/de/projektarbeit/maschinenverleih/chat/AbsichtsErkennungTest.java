package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.chat.AbsichtsErkennung.Absicht;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.ChatFaqRepository;
import de.projektarbeit.maschinenverleih.repository.KategorieRepository;
import de.projektarbeit.maschinenverleih.repository.StandortRepository;

/**
 * Freitext-Erkennung mit festen Beispielsaetzen gegen die ausgelieferten Daten: haeufige Fragen aus Migration 006,
 * Beispielkategorien, -standorte, -maschinen und eigene Begriffe aus db/data.sql. "Heute" ist Donnerstag,
 * der 17.12.2026.
 */
@SpringBootTest
@Transactional
class AbsichtsErkennungTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 17);

    private static final ChatBenutzer KUNDE = ChatBenutzer.mitRolle("kunde", Rolle.KUNDE, 1L);
    private static final ChatBenutzer SACHBEARBEITUNG = ChatBenutzer.mitRolle("sb", Rolle.SACHBEARBEITUNG, null);
    private static final ChatBenutzer BUCHHALTUNG = ChatBenutzer.mitRolle("bh", Rolle.BUCHHALTUNG, null);

    @Autowired
    private AbsichtsErkennung erkennung;

    @Autowired
    private ChatFaqRepository faqs;

    @Autowired
    private KategorieRepository kategorien;

    @Autowired
    private StandortRepository standorte;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FaqKatalog faqKatalog;

    @Autowired
    private SynonymKatalog synonymKatalog;

    private String bagger;
    private String verdichter;
    private String arbeitsbuehne;
    private String radlader;
    private String bielefeld;
    private String guetersloh;
    private String minibagger;

    @BeforeEach
    void idsLesen() {
        // Stand der Datenbank, nicht eines Zwischenspeichers aus einem anderen Test
        faqKatalog.verwerfen();
        synonymKatalog.verwerfen();
        bagger = kategorie("Bagger");
        verdichter = kategorie("Verdichter");
        arbeitsbuehne = kategorie("Arbeitsbuehne");
        radlader = kategorie("Radlader");
        bielefeld = standorte.findByNameIgnoreCase("Bielefeld").orElseThrow().getId().toString();
        guetersloh = standorte.findByNameIgnoreCase("Guetersloh").orElseThrow().getId().toString();
        minibagger = jdbc.queryForObject("SELECT id FROM maschine WHERE inventarnummer = 'M-0001'", Long.class).toString();
    }

    // ---------- Suche ----------

    @Test
    void sucheMitKategorieUndStandortAuchMitTippfehler() {
        assertThat(erkenne("Ich suche einen Bager in Bielefeld", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", bagger, "standort", bielefeld)));
        assertThat(erkenne("Arbeitsbühnen in Gütersloh?", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", arbeitsbuehne, "standort", guetersloh)));
        assertThat(erkenne("Gibt es freie Radlader?", KUNDE)).isEqualTo(suche(Map.of("kategorie", radlader)));
        assertThat(erkenne("Hallo, ich möchte etwas mieten", KUNDE)).isEqualTo(suche(Map.of()));
    }

    @Test
    void sucheUebernimmtDenZeitraum() {
        // "Minibagger" ist eine Maschine der Kategorie Bagger; "morgen" ist hier kein Gruss
        assertThat(erkenne("Minibagger für morgen", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", bagger, "von", "2026-12-18", "bis", "2026-12-18")));
        assertThat(erkenne("Ich suche einen Bagger in Bielefeld für nächste Woche", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", bagger, "standort", bielefeld, "von", "2026-12-21",
                        "bis", "2026-12-25")));
        assertThat(erkenne("Rüttelplatte vom 4.1. bis 8.1.2027", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", verdichter, "von", "2027-01-04", "bis", "2027-01-08")));
    }

    @Test
    void eigeneBegriffeAusDerPflege() {
        // data.sql: hebebuehne -> Arbeitsbuehne, gt -> Guetersloh (kurz, aber bewusst gepflegt), walze -> Verdichter
        assertThat(erkenne("Ich brauche eine Hebebühne in GT", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", arbeitsbuehne, "standort", guetersloh)));
        assertThat(erkenne("Habt ihr Walzen?", KUNDE)).isEqualTo(suche(Map.of("kategorie", verdichter)));
        // tagessatz -> tagesmiete: wird zur Preisfrage
        assertThat(erkenne("Was ist euer Tagessatz für Radlader?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.PREIS, Map.of("kategorie", radlader)));
    }

    @Test
    void sucheWirdErkanntAuchWennDieRolleSieNichtDarf() {
        // Die Erkennung prueft keine Rechte - das macht der ChatService (freundlicher Hinweis statt Audit)
        assertThat(erkenne("Ich suche einen Bagger", BUCHHALTUNG).aktion()).isEqualTo(ChatAktion.MASCHINE_SUCHEN);
    }

    // ---------- Preis und Maschinendaten ----------

    @Test
    void preisMitMaschineOderKategorieUndDauer() {
        assertThat(erkenne("Was kostet der Minibagger für 4 Tage?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.PREIS, Map.of("maschine", minibagger, "tage", "4")));
        assertThat(erkenne("Wie teuer ist ein Radlader eine Woche?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.PREIS, Map.of("kategorie", radlader, "tage", "7")));
        assertThat(erkenne("Was kostet ein Bagger vom 4.1. bis 6.1.2027?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.PREIS, Map.of("kategorie", bagger, "tage", "3", "von", "2027-01-04",
                        "bis", "2027-01-06")));
        // Ohne Bezug bleibt es die Erklaerung, wie der Preis berechnet wird
        assertThat(erkenne("Wie wird der Mietpreis berechnet?", KUNDE)).isEqualTo(faq("Wie wird der Mietpreis berechnet?"));
    }

    @Test
    void maschinendaten() {
        assertThat(erkenne("Welches Baujahr hat der Radlader?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.MASCHINEN_INFO, Map.of("kategorie", radlader)));
        assertThat(erkenne("Hersteller vom Minibagger?", SACHBEARBEITUNG))
                .isEqualTo(new Absicht(ChatAktion.MASCHINEN_INFO, Map.of("maschine", minibagger)));
        assertThat(erkenne("Wann hat M-0001 Wartung?", SACHBEARBEITUNG))
                .isEqualTo(new Absicht(ChatAktion.MASCHINEN_INFO, Map.of("maschine", minibagger)));
    }

    // ---------- Reservierungen, offene Anfragen, Auswertung ----------

    @Test
    void reservierungsstatus() {
        assertThat(erkenne("Ist meine Anfrage bestätigt?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of()));
        assertThat(erkenne("Status von #12", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of("nummer", "12")));
        assertThat(erkenne("Ist Reservierung Nr. 12 bestätigt?", SACHBEARBEITUNG))
                .isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of("nummer", "12")));
        // "Anfrage 3. März" ist ein Datum, keine Nummer
        assertThat(AbsichtsErkennung.nummer("Meine Anfrage 3. März")).isNull();
    }

    @Test
    void offeneAnfragenFuerMitarbeiter() {
        assertThat(erkenne("Wie viele offene Anfragen gibt es?", SACHBEARBEITUNG))
                .isEqualTo(new Absicht(ChatAktion.OFFENE_ANFRAGEN, Map.of()));
        assertThat(erkenne("Gibt es unbearbeitete Anfragen?", BUCHHALTUNG))
                .isEqualTo(new Absicht(ChatAktion.OFFENE_ANFRAGEN, Map.of()));
        // Anleitung statt Liste
        assertThat(erkenne("Wie bearbeite ich offene Anfragen?", SACHBEARBEITUNG))
                .isEqualTo(faq("Wie bearbeite ich offene Anfragen?"));
        // Fuer Kunden sind "offene Anfragen" die eigenen
        assertThat(erkenne("Wie bearbeite ich offene Anfragen?", KUNDE).aktion()).isEqualTo(ChatAktion.RESERVIERUNGEN);
    }

    @Test
    void auswertungMitZeitraumUndGliederung() {
        assertThat(erkenne("Ich brauche eine Auswertung der Buchungen aus dem Jahr 2026 mit Untergliederung für jeden "
                + "Monat", BUCHHALTUNG))
                .isEqualTo(auswertung("2026-01-01", "2026-12-31", "MONAT", null));
        assertThat(erkenne("Buchungen 2026 pro Monat", SACHBEARBEITUNG))
                .isEqualTo(auswertung("2026-01-01", "2026-12-31", "MONAT", null));
        assertThat(erkenne("Umsatz im 1. Quartal 2026 nach Kategorien", BUCHHALTUNG))
                .isEqualTo(auswertung("2026-01-01", "2026-03-31", "KATEGORIE", null));
        assertThat(erkenne("Auswertung letzten Monat je Standort", BUCHHALTUNG))
                .isEqualTo(auswertung("2026-11-01", "2026-11-30", "STANDORT", null));
        assertThat(erkenne("Statistik der Stornierungen dieses Jahr monatlich", SACHBEARBEITUNG))
                .isEqualTo(auswertung("2026-01-01", "2026-12-31", "MONAT", "STORNIERT"));
        // Ohne Zeitraum und Gliederung fragt der Assistent nach
        assertThat(erkenne("Ich brauche eine Auswertung", BUCHHALTUNG))
                .isEqualTo(new Absicht(ChatAktion.AUSWERTUNG, Map.of()));
    }

    // ---------- Haeufige Fragen ----------

    @Test
    void haeufigeFragenAuchMitTippfehlern() {
        assertThat(erkenne("Wie storniere ich?", KUNDE)).isEqualTo(faq("Wie storniere ich eine Reservierung?"));
        assertThat(erkenne("Wie kann ich eine Reservierung stronieren?", KUNDE))
                .isEqualTo(faq("Wie storniere ich eine Reservierung?"));
        assertThat(erkenne("Passwrt ändern", KUNDE)).isEqualTo(faq("Wie ändere ich mein Passwort?"));
        assertThat(erkenne("Was passiert mit meinen Daten? DSGVO", KUNDE))
                .isEqualTo(faq("Was passiert mit meinen Daten im Chat?"));
        assertThat(erkenne("Meine Anfrage wurde abgelehnt, was nun?", KUNDE))
                .isEqualTo(faq("Meine Anfrage wurde abgelehnt – was nun?"));
        assertThat(erkenne("Welche Maschinen und Standorte gibt es?", KUNDE))
                .isEqualTo(faq("Welche Maschinen und Standorte gibt es?"));
        assertThat(erkenne("Welche Maschinen sind neu?", BUCHHALTUNG)).isEqualTo(faq("Welche Maschinen sind neu?"));
    }

    @Test
    void fragenFuerMitarbeiterNurFuerMitarbeiter() {
        assertThat(erkenne("Wo ist der Excel-Export der Abrechnung?", BUCHHALTUNG))
                .isEqualTo(faq("Wo finde ich die Abrechnung und den Excel-Export?"));
        assertThat(erkenne("Wo ist der Excel-Export der Abrechnung?", KUNDE).parameter())
                .doesNotContainEntry(FaqHandler.THEMA, faqId("Wo finde ich die Abrechnung und den Excel-Export?"));
        assertThat(erkenne("Wie lege ich ein Benutzerkonto an?", SACHBEARBEITUNG).parameter())
                .doesNotContainEntry(FaqHandler.THEMA, faqId("Wie lege ich ein Benutzerkonto an?"));
    }

    // ---------- Smalltalk ----------

    @Test
    void smalltalkUndThemen() {
        assertThat(erkenne("Hallo", KUNDE)).isEqualTo(start(StartHandler.GRUSS));
        assertThat(erkenne("Moin!", KUNDE)).isEqualTo(start(StartHandler.GRUSS));
        assertThat(erkenne("Guten Morgen", KUNDE)).isEqualTo(start(StartHandler.GRUSS));
        assertThat(erkenne("Danke!", KUNDE)).isEqualTo(start(StartHandler.DANK));
        assertThat(erkenne("Tschüss", KUNDE)).isEqualTo(start(StartHandler.ABSCHIED));
        assertThat(erkenne("Hilfe", KUNDE)).isEqualTo(start(StartHandler.HILFE));
        assertThat(erkenne("Welche Themen gibt es?", KUNDE)).isEqualTo(new Absicht(ChatAktion.THEMEN, Map.of()));
        // Gruss und Anliegen: Das Anliegen gewinnt
        assertThat(erkenne("Hallo, ich suche einen Bagger", KUNDE).aktion()).isEqualTo(ChatAktion.MASCHINE_SUCHEN);
    }

    @Test
    void unverstandenesUndLeeres() {
        assertThat(erkenne("xyzzy plugh", KUNDE)).isEqualTo(start(StartHandler.UNKLAR));
        assertThat(erkenne("Welcher Kreis?", KUNDE)).isEqualTo(start(StartHandler.UNKLAR));
        assertThat(erkenne("", KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
        assertThat(erkenne("  ?! ", KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
        assertThat(erkenne(null, KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
    }

    // ---------- Ticketsystem (US 17, Teil F) ----------

    @Test
    void anliegenMeldenUndTicketStatusOhneReservierungenZuBrechen() {
        // Stoerung, Schaden, Defekt, Reklamation -> Verweis auf das Meldeformular
        assertThat(erkenne("Der Minibagger funktioniert nicht", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()));
        assertThat(erkenne("Der Bagger ist kaputt", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()));
        assertThat(erkenne("Ich möchte einen Schaden melden", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()));
        assertThat(erkenne("Reklamation zur Maschine", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()));
        assertThat(erkenne("Störung melden", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()));

        // Status eigener Anliegen bzw. offener Tickets
        assertThat(erkenne("Stand meines Anliegens", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKETS, Map.of()));
        assertThat(erkenne("Meine Anliegen", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKETS, Map.of()));
        assertThat(erkenne("Stand von Anliegen Nr. 12", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.TICKETS, Map.of()));
        assertThat(erkenne("Wie viele offene Tickets gibt es?", SACHBEARBEITUNG))
                .isEqualTo(new Absicht(ChatAktion.TICKETS, Map.of()));

        // "Anfrage", "#12", "Nr. 12" und "Anfrage 12" bleiben Reservierungen
        assertThat(erkenne("Meine Anfrage", KUNDE).aktion()).isEqualTo(ChatAktion.RESERVIERUNGEN);
        assertThat(erkenne("#12", KUNDE)).isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of("nummer", "12")));
        assertThat(erkenne("Nr. 12", KUNDE)).isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of("nummer", "12")));
        assertThat(erkenne("Anfrage 12", KUNDE)).isEqualTo(new Absicht(ChatAktion.RESERVIERUNGEN, Map.of("nummer", "12")));
    }

    // ---------- Hilfen ----------

    private Absicht erkenne(String text, ChatBenutzer benutzer) {
        return erkennung.erkenne(text, benutzer, HEUTE);
    }

    private String kategorie(String name) {
        return kategorien.findByNameIgnoreCase(name).orElseThrow().getId().toString();
    }

    private String faqId(String frage) {
        return faqs.findByFrageIgnoreCase(frage).orElseThrow(() -> new AssertionError("FAQ fehlt: " + frage))
                .getId().toString();
    }

    private Absicht faq(String frage) {
        return new Absicht(ChatAktion.FAQ, Map.of(FaqHandler.THEMA, faqId(frage)));
    }

    private static Absicht suche(Map<String, String> parameter) {
        return new Absicht(ChatAktion.MASCHINE_SUCHEN, parameter);
    }

    private static Absicht auswertung(String von, String bis, String gruppe, String status) {
        var parameter = new HashMap<String, String>();
        parameter.put(AuswertungHandler.VON, von);
        parameter.put(AuswertungHandler.BIS, bis);
        parameter.put(AuswertungHandler.GRUPPE, gruppe);
        if (status != null) {
            parameter.put(AuswertungHandler.STATUS, status);
        }
        return new Absicht(ChatAktion.AUSWERTUNG, parameter);
    }

    private static Absicht start(String anlass) {
        return new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, anlass));
    }
}
