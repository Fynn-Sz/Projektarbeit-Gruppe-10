package de.projektarbeit.maschinenverleih.chat;

import java.util.Arrays;
import java.util.List;

/**
 * Ein Stichwort fuer die Freitext-Erkennung.
 * <p>
 * Schreibweise in Listen: {@code "storn*:3 absagen =frei"} - Woerter durch Leerzeichen getrennt.
 * <ul>
 *   <li>{@code *} am Ende: ein Wortanfang genuegt ("storn*" passt zu "stornieren", "Stornierung"). Ab 5 Buchstaben
 *       darf der Wortstamm auch mitten im Wort stehen, wie in zusammengesetzten Woertern ("preis*" in
 *       "Mietpreis").</li>
 *   <li>{@code =} am Anfang: keine Tippfehler erlauben (z. B. "=frei", damit nicht "Freigabe" passt).</li>
 *   <li>{@code :n} am Ende: Gewicht, ohne Angabe 2.</li>
 * </ul>
 * Die Stichwoerter werden wie der Freitext normalisiert (siehe {@link TextNormalisierer}).
 *
 * @param wort   normalisiertes Wort bzw. normalisierter Wortstamm
 * @param anfang true: das Wort muss nur so beginnen
 * @param streng true: keine Tippfehler erlauben
 */
public record Stichwort(String wort, boolean anfang, boolean streng, int gewicht) {

    static final int STANDARD_GEWICHT = 2;

    /** Ab dieser Laenge darf ein Wortstamm auch innerhalb eines Wortes stehen. */
    static final int MIN_LAENGE_IM_WORT = 5;

    /** Hoechstes Gewicht - damit ein einzelnes Stichwort nicht jede andere Antwort verdraengt. */
    public static final int MAX_GEWICHT = 9;

    /**
     * Liste aus der Kurzschreibweise lesen.
     *
     * @throws IllegalArgumentException bei einem ungueltigen Stichwort (Meldung nennt es)
     */
    public static List<Stichwort> liste(String kurzschreibweise) {
        return teile(kurzschreibweise).stream().map(Stichwort::von).toList();
    }

    /** Wie {@link #liste}, ungueltige Stichwoerter werden aber uebersprungen (fuer Daten aus der Datenbank). */
    public static List<Stichwort> listeOhneFehler(String kurzschreibweise) {
        var stichwoerter = new java.util.ArrayList<Stichwort>();
        for (String teil : teile(kurzschreibweise)) {
            try {
                stichwoerter.add(von(teil));
            } catch (IllegalArgumentException e) {
                // ueberspringen
            }
        }
        return List.copyOf(stichwoerter);
    }

    private static List<String> teile(String kurzschreibweise) {
        if (kurzschreibweise == null) {
            return List.of();
        }
        return Arrays.stream(kurzschreibweise.trim().split("\\s+")).filter(teil -> !teil.isEmpty()).toList();
    }

    static Stichwort von(String teil) {
        int gewicht = STANDARD_GEWICHT;
        String wort = teil;
        int doppelpunkt = wort.lastIndexOf(':');
        if (doppelpunkt > 0) {
            String zahl = wort.substring(doppelpunkt + 1);
            if (!zahl.matches("\\d{1,2}")) {
                throw new IllegalArgumentException("Ungueltiges Stichwort: " + teil);
            }
            gewicht = Integer.parseInt(zahl);
            wort = wort.substring(0, doppelpunkt);
        }
        boolean streng = wort.startsWith("=");
        if (streng) {
            wort = wort.substring(1);
        }
        boolean anfang = wort.endsWith("*");
        if (anfang) {
            wort = wort.substring(0, wort.length() - 1);
        }
        // Nur Buchstaben (auch Umlaute) und Ziffern - "<script>" oder "excel-export" wuerden sonst still zu einem
        // anderen Wort, als in der Pflege steht
        String normalisiert = TextNormalisierer.normalisiere(wort);
        if (!wort.matches("[\\p{L}\\p{N}]+") || normalisiert.isEmpty() || normalisiert.contains(" ")
                || gewicht < 1 || gewicht > MAX_GEWICHT) {
            throw new IllegalArgumentException("Ungueltiges Stichwort: " + teil);
        }
        return new Stichwort(normalisiert, anfang, streng, gewicht);
    }

    /** Passt ein (normalisiertes) Wort aus dem Freitext zu diesem Stichwort? */
    public boolean passt(String eingabeWort) {
        if (!anfang) {
            return streng ? eingabeWort.equals(wort) : Aehnlichkeit.gleich(eingabeWort, wort);
        }
        if (eingabeWort.startsWith(wort) || (wort.length() >= MIN_LAENGE_IM_WORT && eingabeWort.contains(wort))) {
            return true;
        }
        return !streng && Aehnlichkeit.beginntMit(eingabeWort, wort);
    }

    /** Summe der Gewichte aller Stichwoerter, die in den Woertern vorkommen (jedes Stichwort zaehlt einmal). */
    public static int punkte(List<Stichwort> stichwoerter, List<String> woerter) {
        int summe = 0;
        for (Stichwort stichwort : stichwoerter) {
            if (woerter.stream().anyMatch(stichwort::passt)) {
                summe += stichwort.gewicht();
            }
        }
        return summe;
    }
}
