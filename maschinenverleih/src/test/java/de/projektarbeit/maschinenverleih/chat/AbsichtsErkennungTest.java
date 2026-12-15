package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.EIGENE_KUNDENDATEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.HISTORIE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import de.projektarbeit.maschinenverleih.chat.AbsichtsErkennung.Absicht;
import de.projektarbeit.maschinenverleih.dto.KategorieResponse;
import de.projektarbeit.maschinenverleih.dto.StandortResponse;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/** Freitext-Erkennung mit festen Kategorien und Standorten (ohne Datenbank). */
class AbsichtsErkennungTest {

    private static final ChatBenutzer KUNDE = new ChatBenutzer("kunde",
            Set.of(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN));
    private static final ChatBenutzer SACHBEARBEITUNG = new ChatBenutzer("sb", Set.of(STAMMDATEN_LESEN,
            STAMMDATEN_BEARBEITEN, HISTORIE_LESEN, RESERVIERUNGEN_ALLE_LESEN, RESERVIERUNGEN_ALLE_BEARBEITEN,
            RESERVIERUNGEN_FREIGEBEN));
    private static final ChatBenutzer BUCHHALTUNG = new ChatBenutzer("bh",
            Set.of(STAMMDATEN_LESEN, RESERVIERUNGEN_ALLE_LESEN, ABRECHNUNG_EXPORTIEREN));

    private final AbsichtsErkennung erkennung = new AbsichtsErkennung(new FaqKatalog(),
            new KategorieService(null) {
                @Override
                public List<KategorieResponse> alle() {
                    return List.of(new KategorieResponse(1L, "Bagger"), new KategorieResponse(2L, "Verdichter"),
                            new KategorieResponse(3L, "Arbeitsbühne"), new KategorieResponse(4L, "Radlader"));
                }
            },
            new StandortService(null) {
                @Override
                public List<StandortResponse> alle() {
                    return List.of(new StandortResponse(1L, "Bielefeld", "Lagerweg 3", "33602", "Bielefeld"),
                            new StandortResponse(2L, "Gütersloh", "Industriestr. 5", "33330", "Gütersloh"));
                }
            });

    @Test
    void sucheMitKategorieUndStandortAuchMitTippfehler() {
        assertThat(erkennung.erkenne("Ich suche einen Bager in Bielefeld", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", "1", "standort", "1")));
        assertThat(erkennung.erkenne("Arbeitsbühnen in Gütersloh?", KUNDE))
                .isEqualTo(suche(Map.of("kategorie", "3", "standort", "2")));
        assertThat(erkennung.erkenne("Gibt es freie Radlader?", KUNDE)).isEqualTo(suche(Map.of("kategorie", "4")));
        // zusammengesetztes Wort; "morgen" ist hier kein Gruss
        assertThat(erkennung.erkenne("Minibagger für morgen", KUNDE)).isEqualTo(suche(Map.of("kategorie", "1")));
        assertThat(erkennung.erkenne("Hallo, ich möchte etwas mieten", KUNDE)).isEqualTo(suche(Map.of()));
    }

    @Test
    void sucheWirdErkanntAuchWennDieRolleSieNichtDarf() {
        // Die Erkennung prueft keine Rechte - das macht der ChatService (freundlicher Hinweis statt Audit)
        assertThat(erkennung.erkenne("Ich suche einen Bagger", BUCHHALTUNG).aktion())
                .isEqualTo(ChatAktion.MASCHINE_SUCHEN);
    }

    @Test
    void haeufigeFragenAuchMitTippfehlern() {
        assertThat(erkennung.erkenne("Wie storniere ich?", KUNDE)).isEqualTo(faq("stornieren"));
        assertThat(erkennung.erkenne("Wie kann ich eine Reservierung stronieren?", KUNDE))
                .isEqualTo(faq("stornieren"));
        assertThat(erkennung.erkenne("Wie wird der Mietpreis berechnet?", KUNDE)).isEqualTo(faq("preise"));
        assertThat(erkennung.erkenne("Passwrt ändern", KUNDE)).isEqualTo(faq("passwort"));
        assertThat(erkennung.erkenne("Was passiert mit meinen Daten? DSGVO", KUNDE)).isEqualTo(faq("datenschutz"));
    }

    @Test
    void fragenDerMitarbeiterNurFuerMitarbeiter() {
        assertThat(erkennung.erkenne("Wie bearbeite ich offene Anfragen?", SACHBEARBEITUNG))
                .isEqualTo(faq("anfragen-bearbeiten"));
        assertThat(erkennung.erkenne("Wie bearbeite ich offene Anfragen?", KUNDE).parameter())
                .doesNotContainEntry(FaqHandler.THEMA, "anfragen-bearbeiten");
        assertThat(erkennung.erkenne("Ich brauche eine Auswertung der Buchungen aus dem Jahr 2026 mit "
                + "Untergliederung für jeden Monat", BUCHHALTUNG)).isEqualTo(faq("abrechnung"));
        assertThat(erkennung.erkenne("Wo ist der Excel-Export der Abrechnung?", KUNDE).parameter())
                .doesNotContainEntry(FaqHandler.THEMA, "abrechnung");
    }

    @Test
    void smalltalkUndThemen() {
        assertThat(erkennung.erkenne("Hallo", KUNDE)).isEqualTo(start(StartHandler.GRUSS));
        assertThat(erkennung.erkenne("Moin!", KUNDE)).isEqualTo(start(StartHandler.GRUSS));
        assertThat(erkennung.erkenne("Danke!", KUNDE)).isEqualTo(start(StartHandler.DANK));
        assertThat(erkennung.erkenne("Tschüss", KUNDE)).isEqualTo(start(StartHandler.ABSCHIED));
        assertThat(erkennung.erkenne("Hilfe", KUNDE)).isEqualTo(start(StartHandler.HILFE));
        assertThat(erkennung.erkenne("Welche Themen gibt es?", KUNDE))
                .isEqualTo(new Absicht(ChatAktion.THEMEN, Map.of()));
        // Gruss und Anliegen: Das Anliegen gewinnt
        assertThat(erkennung.erkenne("Hallo, ich suche einen Bagger", KUNDE).aktion())
                .isEqualTo(ChatAktion.MASCHINE_SUCHEN);
    }

    @Test
    void unverstandenesUndLeeres() {
        assertThat(erkennung.erkenne("xyzzy plugh", KUNDE)).isEqualTo(start(StartHandler.UNKLAR));
        assertThat(erkennung.erkenne("Welcher Kreis?", KUNDE)).isEqualTo(start(StartHandler.UNKLAR));
        assertThat(erkennung.erkenne("", KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
        assertThat(erkennung.erkenne("  ?! ", KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
        assertThat(erkennung.erkenne(null, KUNDE)).isEqualTo(new Absicht(ChatAktion.START, Map.of()));
    }

    private static Absicht suche(Map<String, String> parameter) {
        return new Absicht(ChatAktion.MASCHINE_SUCHEN, parameter);
    }

    private static Absicht faq(String thema) {
        return new Absicht(ChatAktion.FAQ, Map.of(FaqHandler.THEMA, thema));
    }

    private static Absicht start(String anlass) {
        return new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, anlass));
    }
}
