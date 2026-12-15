package de.projektarbeit.maschinenverleih.chat;

/**
 * Unscharfer Wortvergleich (Fuzzy Matching), damit kleine Tippfehler nicht stoeren: "Bager" findet "Bagger",
 * "stronieren" findet "stornieren".
 * <p>
 * Gemessen wird die Zahl der Tippfehler (Damerau-Levenshtein-Distanz: ein Buchstabe zu viel, zu wenig, falsch
 * oder zwei vertauscht). Erlaubt sind bei kurzen Woertern keine, ab 5 Buchstaben einer und ab 9 Buchstaben zwei
 * Fehler. Der erste Buchstabe muss stimmen - sonst wuerde z. B. "Kreis" als "Preis" erkannt.
 */
public final class Aehnlichkeit {

    private Aehnlichkeit() {
    }

    /** Wie viele Tippfehler bei einem Wort dieser Laenge noch als Treffer gelten. */
    static int erlaubteFehler(int laenge) {
        if (laenge >= 9) {
            return 2;
        }
        return laenge >= 5 ? 1 : 0;
    }

    /** Ganzes Wort gleich - bis auf erlaubte Tippfehler. */
    public static boolean gleich(String wort, String ziel) {
        if (wort.equals(ziel)) {
            return true;
        }
        int fehler = erlaubteFehler(ziel.length());
        return fehler > 0 && gleicherAnfang(wort, ziel)
                && Math.abs(wort.length() - ziel.length()) <= fehler
                && distanz(wort, ziel) <= fehler;
    }

    /** Wort beginnt mit dem Wortstamm ("stornieren" mit "storn") - bis auf erlaubte Tippfehler. */
    public static boolean beginntMit(String wort, String stamm) {
        if (wort.startsWith(stamm)) {
            return true;
        }
        int fehler = erlaubteFehler(stamm.length());
        if (fehler == 0 || !gleicherAnfang(wort, stamm)) {
            return false;
        }
        // Ein Tippfehler kann den Anfang kuerzer oder laenger machen - deshalb mehrere Laengen probieren
        for (int laenge = stamm.length() - fehler; laenge <= stamm.length() + fehler; laenge++) {
            if (laenge > 0 && laenge <= wort.length() && distanz(wort.substring(0, laenge), stamm) <= fehler) {
                return true;
            }
        }
        return false;
    }

    private static boolean gleicherAnfang(String a, String b) {
        return !a.isEmpty() && !b.isEmpty() && a.charAt(0) == b.charAt(0);
    }

    /**
     * Zahl der Tippfehler zwischen zwei Woertern (Einfuegen, Loeschen, Ersetzen, Vertauschen benachbarter
     * Buchstaben; "Optimal String Alignment").
     */
    static int distanz(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int kosten = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + kosten);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
