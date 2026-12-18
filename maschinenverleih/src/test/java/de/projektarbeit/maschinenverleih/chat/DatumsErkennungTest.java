package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.Period;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import de.projektarbeit.maschinenverleih.chat.DatumsErkennung.Richtung;
import de.projektarbeit.maschinenverleih.chat.DatumsErkennung.Zeitangabe;

/**
 * Feste Beispielsaetze fuer die Datumserkennung. "Heute" ist immer Donnerstag, der 17.12.2026 - so sind alle
 * Ergebnisse eindeutig.
 */
class DatumsErkennungTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 17);

    @ParameterizedTest(name = "Suche: \"{0}\" -> {1} bis {2}")
    @CsvSource(delimiter = ';', value = {
            "heute; 2026-12-17; 2026-12-17",
            "morgen; 2026-12-18; 2026-12-18",
            "übermorgen; 2026-12-19; 2026-12-19",
            "am Freitag; 2026-12-18; 2026-12-18",
            "nächsten Montag; 2026-12-21; 2026-12-21",
            "3.3.; 2027-03-03; 2027-03-03",
            "03.03.2027; 2027-03-03; 2027-03-03",
            "3. März; 2027-03-03; 2027-03-03",
            "2027-03-03; 2027-03-03; 2027-03-03",
            "vom 3. bis 5. März; 2027-03-03; 2027-03-05",
            "3.–5.3.; 2027-03-03; 2027-03-05",
            "vom 28.12. bis 2.1.; 2026-12-28; 2027-01-02",
            "Montag bis Mittwoch; 2026-12-21; 2026-12-23",
            "morgen bis Dienstag; 2026-12-18; 2026-12-22",
            "nächste Woche; 2026-12-21; 2026-12-25",
            "am Wochenende; 2026-12-19; 2026-12-20",
            "im März; 2027-03-01; 2027-03-31",
            "nächsten Monat; 2027-01-01; 2027-01-31",
            "ab morgen für 3 Tage; 2026-12-18; 2026-12-20",
            "eine Woche ab dem 4.1.; 2027-01-04; 2027-01-10",
            "bis Freitag; 2026-12-17; 2026-12-18",
            "Ich suche einen Bagger vom 4.1. bis 8.1.2027 in Bielefeld; 2027-01-04; 2027-01-08"
    })
    void zeitraeumeFuerDieSuche(String text, LocalDate von, LocalDate bis) {
        Zeitangabe zeit = DatumsErkennung.erkenne(text, HEUTE, Richtung.ZUKUNFT);
        assertThat(zeit.von()).as("von").isEqualTo(von);
        assertThat(zeit.bis()).as("bis").isEqualTo(bis);
    }

    @ParameterizedTest(name = "Auswertung: \"{0}\" -> {1} bis {2}")
    @CsvSource(delimiter = ';', value = {
            "im Jahr 2026; 2026-01-01; 2026-12-31",
            "Buchungen 2025 pro Monat; 2025-01-01; 2025-12-31",
            "dieses Jahr; 2026-01-01; 2026-12-31",
            "letztes Jahr; 2025-01-01; 2025-12-31",
            "letzten Monat; 2026-11-01; 2026-11-30",
            "diesen Monat; 2026-12-01; 2026-12-31",
            "im März; 2026-03-01; 2026-03-31",
            "1. Quartal 2026; 2026-01-01; 2026-03-31",
            "Q2; 2026-04-01; 2026-06-30",
            "letztes Quartal; 2026-07-01; 2026-09-30",
            "seit 1.10.; 2026-10-01; 2026-12-17",
            "vom 1.3. bis 31.5.2026; 2026-03-01; 2026-05-31"
    })
    void zeitraeumeFuerDieAuswertung(String text, LocalDate von, LocalDate bis) {
        Zeitangabe zeit = DatumsErkennung.erkenne(text, HEUTE, Richtung.VERGANGENHEIT);
        assertThat(zeit.von()).as("von").isEqualTo(von);
        assertThat(zeit.bis()).as("bis").isEqualTo(bis);
    }

    @ParameterizedTest(name = "Dauer: \"{0}\" -> {1} Tage")
    @CsvSource(delimiter = ';', value = {
            "für 4 Tage; 4",
            "Was kostet der Minibagger für 4 Tage?; 4",
            "zwei Tage; 2",
            "eine Woche; 7",
            "für zwei Wochen; 14"
    })
    void dauerOhneAnfang(String text, int tage) {
        Zeitangabe zeit = DatumsErkennung.erkenne(text, HEUTE, Richtung.ZUKUNFT);
        assertThat(zeit.vollstaendig()).isFalse();
        assertThat(zeit.tage()).isEqualTo(tage);
    }

    @ParameterizedTest(name = "Kein Datum: \"{0}\"")
    @CsvSource(delimiter = ';', value = {
            "Ich suche einen Bagger",
            "Status von #12",
            "Was kostet die Scherenbühne GS-1932?",
            "Minibagger CAT 301.7",
            "31.2.",
            "32.13.2026",
            "Guten Morgen",
            "Wie viele offene Anfragen gibt es?"
    })
    void keineDatumsangabe(String text) {
        Zeitangabe zeit = DatumsErkennung.erkenne(text, HEUTE, Richtung.ZUKUNFT);
        assertThat(zeit.von()).isNull();
        assertThat(zeit.bis()).isNull();
    }

    @ParameterizedTest(name = "Unsinn ohne Ausnahme: \"{0}\"")
    @CsvSource(delimiter = ';', value = {
            "vom 99999999.12. bis 3.",
            "bis bis bis",
            "ab ab für für Tage",
            "für 99999999999999999999 Tage",
            "Q9 2026",
            "29.2.2027"
    })
    void wirftNie(String text) {
        for (Richtung richtung : Richtung.values()) {
            Zeitangabe zeit = DatumsErkennung.erkenne(text, HEUTE, richtung);
            assertThat(zeit).isNotNull();
            if (zeit.vollstaendig()) {
                assertThat(zeit.bis()).isAfterOrEqualTo(zeit.von());
            }
            if (zeit.dauer() != null) {
                assertThat(zeit.dauer()).isNotEqualTo(Period.ZERO);
            }
        }
    }
}
