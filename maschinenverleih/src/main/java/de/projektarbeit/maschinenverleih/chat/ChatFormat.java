package de.projektarbeit.maschinenverleih.chat;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Zahlen, Betraege und Daten so, wie sie im Chat stehen (deutsches Format). */
final class ChatFormat {

    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    static final DateTimeFormatter TAG_MONAT = DateTimeFormatter.ofPattern("dd.MM.");

    private ChatFormat() {
    }

    /** "1.234,50 €" - mit geschuetztem Leerzeichen, damit Betrag und Zeichen nie getrennt umbrechen. */
    static String euro(BigDecimal betrag) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY)).format(betrag) + "\u00a0€";
    }

    /** "1.250" */
    static String zahl(long zahl) {
        return new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.GERMANY)).format(zahl);
    }

    static String datum(LocalDate datum) {
        return datum.format(DATUM);
    }

    /** "03.03.2027 – 05.03.2027 (3 Miettage)"; ein einzelner Tag ohne Bindestrich. */
    static String zeitraum(LocalDate von, LocalDate bis) {
        long tage = ChronoUnit.DAYS.between(von, bis) + 1;
        String text = von.equals(bis) ? datum(von) : datum(von) + " – " + datum(bis);
        return text + " (" + anzahl(tage, "Miettag", "Miettage") + ")";
    }

    /** "1 Tag", "3 Tage" */
    static String anzahl(long anzahl, String einzahl, String mehrzahl) {
        return zahl(anzahl) + " " + (anzahl == 1 ? einzahl : mehrzahl);
    }
}
