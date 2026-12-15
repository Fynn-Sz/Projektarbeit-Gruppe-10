package de.projektarbeit.maschinenverleih.chat;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Bringt Freitext in eine einheitliche Form, damit "Arbeitsbühne", "ARBEITSBUEHNE" und "arbeitsbühne!"
 * gleich behandelt werden: Kleinbuchstaben, Umlaute ausgeschrieben (ä -> ae, ß -> ss), Akzente entfernt,
 * Satzzeichen durch Leerzeichen ersetzt.
 */
public final class TextNormalisierer {

    private TextNormalisierer() {
    }

    public static String normalisiere(String text) {
        if (text == null) {
            return "";
        }
        // NFC zuerst: macOS schickt Umlaute manchmal zerlegt (a + Trema) - dann griffe das Ersetzen nicht
        String klein = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.GERMAN)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
        String ohneAkzente = Normalizer.normalize(klein, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return ohneAkzente.replaceAll("[^a-z0-9]+", " ").strip();
    }

    /** Die einzelnen Woerter des normalisierten Textes. */
    public static List<String> woerter(String text) {
        String normalisiert = normalisiere(text);
        return normalisiert.isEmpty() ? List.of() : Arrays.asList(normalisiert.split(" "));
    }
}
