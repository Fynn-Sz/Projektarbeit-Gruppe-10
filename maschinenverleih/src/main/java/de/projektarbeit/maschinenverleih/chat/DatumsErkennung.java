package de.projektarbeit.maschinenverleih.chat;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Period;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erkennt Datumsangaben und Zeitraeume in Freitext - regelbasiert, ohne KI. Beispiele:
 * <ul>
 *   <li>Tage: "heute", "morgen", "übermorgen", "am Freitag", "nächsten Montag", "3.3.", "03.03.2027",
 *       "3. März", "2027-03-03"</li>
 *   <li>Zeitraeume: "vom 3. bis 5. März", "3.–5.3.", "Montag bis Mittwoch", "morgen bis Freitag", "nächste Woche",
 *       "am Wochenende", "im März", "nächsten Monat", "Q1 2026", "1. Quartal", "2026", "letztes Jahr"</li>
 *   <li>Dauer: "für 4 Tage", "eine Woche", "zwei Wochen", "einen Monat" - mit Start ("ab morgen für 3 Tage")
 *       ergibt das einen Zeitraum</li>
 * </ul>
 * Angaben ohne Jahr werden je nach {@link Richtung} ergaenzt: Fuer eine Suche ist mit "3. März" der naechste
 * 3. März gemeint, fuer eine Auswertung der letzte. Ungueltiges (z. B. "31.2.") wird ignoriert - die Methode
 * wirft nie eine Ausnahme.
 */
public final class DatumsErkennung {

    /** Wohin unvollstaendige Angaben ergaenzt werden. */
    public enum Richtung {
        /** Suche, Preis: naechster passender Tag; Zeitraeume beginnen fruehestens heute. */
        ZUKUNFT,
        /** Auswertung: letzter passender Tag bzw. Monat. */
        VERGANGENHEIT
    }

    /**
     * Ergebnis - jede Angabe kann fehlen.
     *
     * @param von   erster Tag
     * @param bis   letzter Tag (einschliesslich)
     * @param dauer genannte Dauer, z. B. 4 Tage
     */
    public record Zeitangabe(LocalDate von, LocalDate bis, Period dauer) {

        public static final Zeitangabe KEINE = new Zeitangabe(null, null, null);

        public boolean vollstaendig() {
            return von != null && bis != null;
        }

        public boolean leer() {
            return von == null && bis == null && dauer == null;
        }

        /** Zahl der Tage: aus dem Zeitraum, sonst aus der Dauer (ein Monat = 30 Tage), sonst {@code null}. */
        public Integer tage() {
            if (vollstaendig()) {
                long tage = ChronoUnit.DAYS.between(von, bis) + 1;
                return tage < 1 || tage > Integer.MAX_VALUE ? null : (int) tage;
            }
            if (dauer != null) {
                return dauer.getYears() * 365 + dauer.getMonths() * 30 + dauer.getDays();
            }
            return null;
        }
    }

    private static final String MONATE = "januar|jaenner|februar|maerz|marz|april|mai|juni|juli|august|september"
            + "|oktober|november|dezember";
    private static final String MONATE_KURZ = MONATE + "|jan|feb|mrz|apr|jun|jul|aug|sept|sep|okt|nov|dez";
    private static final String NAECHSTE = "naechste|kommende|uebernaechste";
    private static final String LETZTE = "letzte|vergangene|vorige";
    private static final String WOCHENTAGE = "montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag";
    private static final String JAHR = "(?:19|20)\\d{2}";
    private static final String ANZAHL = "\\d{1,3}|einen|eine|ein|zwei|drei|vier|fuenf|sechs|sieben|acht|neun|zehn"
            + "|elf|zwoelf|vierzehn";

    private static final Pattern MUSTER = Pattern.compile(String.join("|",
            "(?<iso>\\b\\d{4}-\\d{2}-\\d{2}\\b)",
            // zweistelliges Jahr nur direkt angehaengt ("3.3.27"), sonst waere "3.3. 10 Uhr" das Jahr 2010
            "(?<dTag>\\b\\d{1,2})\\.\\s?(?<dMonat>\\d{1,2})\\.(?:(?<dJahr>" + JAHR + "|\\d{2})\\b|\\s(?<dJahrB>" + JAHR
                    + ")\\b)?",
            "(?<nTag>\\b\\d{1,2})\\.?\\s?(?<nMonat>" + MONATE_KURZ + ")\\b\\.?(?:\\s(?<nJahr>" + JAHR + ")\\b)?",
            "(?<nurTag>\\b\\d{1,2})\\.(?=\\s?(?:-|bis\\b))",
            "(?:\\bq(?<q1>[1-4])\\b|\\b(?<q2>[1-4])\\.\\s?quartal\\b|\\b(?<q3>erste|zweite|dritte|vierte)[snmr]?\\squartal\\b)"
                    + "(?:[\\s/](?<qJahr>" + JAHR + ")\\b)?",
            "\\b(?<qMod>diese|" + LETZTE + "|" + NAECHSTE + ")[snmr]?\\squartal\\b",
            "\\b(?<mName>" + MONATE + ")\\b(?:\\s(?<mJahr>" + JAHR + ")\\b)?",
            "\\b(?<mMod>diese|" + LETZTE + "|" + NAECHSTE + ")[snmr]?\\smonat\\b",
            "\\b(?<vormonat>vormonat)\\b",
            "\\b(?<wMod>diese|" + LETZTE + "|" + NAECHSTE + ")[snmr]?\\swoche\\b",
            "\\b(?:(?<weMod>diese|naechste|kommende)[snmr]?\\s)?(?<we>wochenende)\\b",
            "\\b(?<jMod>diese|" + LETZTE + "|naechste|kommende)[snmr]?\\sjahr\\b",
            "\\b(?<vorjahr>vorjahr)\\b",
            "(?<rel>\\bheute\\b|\\buebermorgen\\b|(?<!guten\\s)\\bmorgen\\b|\\bvorgestern\\b|\\bgestern\\b)",
            "\\b(?:(?<wtMod>" + NAECHSTE + "|" + LETZTE + ")[snmr]?\\s)?(?<wt>" + WOCHENTAGE + ")s?\\b",
            "\\b(?<anzahl>" + ANZAHL + ")\\s(?<einheit>tagen|tage|tag|wochen|woche|monaten|monate|monat)\\b",
            "\\b(?<jahr>20\\d{2})\\b",
            "\\b(?<bis>bis)\\b",
            "(?<strich>-)",
            "\\b(?<ab>ab|seit)\\b"));

    private static final Map<String, Integer> ZAHLWOERTER = Map.ofEntries(Map.entry("ein", 1), Map.entry("eine", 1),
            Map.entry("einen", 1), Map.entry("zwei", 2), Map.entry("drei", 3), Map.entry("vier", 4),
            Map.entry("fuenf", 5), Map.entry("sechs", 6), Map.entry("sieben", 7), Map.entry("acht", 8),
            Map.entry("neun", 9), Map.entry("zehn", 10), Map.entry("elf", 11), Map.entry("zwoelf", 12),
            Map.entry("vierzehn", 14));

    private static final Map<String, Integer> MONATSNUMMERN = Map.ofEntries(Map.entry("jan", 1),
            Map.entry("jaenner", 1), Map.entry("feb", 2), Map.entry("maerz", 3), Map.entry("marz", 3),
            Map.entry("mrz", 3), Map.entry("apr", 4), Map.entry("mai", 5), Map.entry("jun", 6), Map.entry("jul", 7),
            Map.entry("aug", 8), Map.entry("sep", 9), Map.entry("okt", 10), Map.entry("nov", 11),
            Map.entry("dez", 12));

    private static final Map<String, Integer> ORDNUNGSZAHLEN = Map.of("erste", 1, "zweite", 2, "dritte", 3,
            "vierte", 4);

    /** Laengste Dauer, die als Angabe zaehlt (mehr ergibt fuer Miete und Auswertung keinen Sinn). */
    static final int MAX_DAUER_TAGE = 3 * 366;

    private DatumsErkennung() {
    }

    // ---------- Teile, wie sie im Text stehen ----------

    private sealed interface Teil permits Punkt, Spanne, Dauer, NurTag, Bis, Strich, Ab {
    }

    /** Ein einzelner Tag; {@code mitJahr}: Jahr stand im Text. */
    private record Punkt(LocalDate tag, boolean mitJahr) implements Teil {
    }

    private record Spanne(LocalDate von, LocalDate bis) implements Teil {
    }

    private record Dauer(Period periode) implements Teil {
    }

    /** "3." in "vom 3. bis 5. März" - Monat und Jahr kommen vom zweiten Tag. */
    private record NurTag(int tag) implements Teil {
    }

    private record Bis() implements Teil {
    }

    private record Strich() implements Teil {
    }

    private record Ab() implements Teil {
    }

    /** Zeitangabe im Text erkennen. Ohne Angabe: {@link Zeitangabe#KEINE}. */
    public static Zeitangabe erkenne(String text, LocalDate heute, Richtung richtung) {
        if (text == null || text.isBlank()) {
            return Zeitangabe.KEINE;
        }
        List<Teil> teile = teile(vorbereiten(text), heute, richtung);
        return kombiniere(teile, heute, richtung);
    }

    static String vorbereiten(String text) {
        String s = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.GERMAN)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .replace('–', '-').replace('—', '-');
        return s.replaceAll("\\s+", " ");
    }

    private static List<Teil> teile(String text, LocalDate heute, Richtung richtung) {
        var teile = new ArrayList<Teil>();
        Matcher m = MUSTER.matcher(text);
        while (m.find()) {
            try {
                Teil teil = teil(m, heute, richtung);
                if (teil != null) {
                    teile.add(teil);
                }
            } catch (DateTimeException | NumberFormatException e) {
                // z. B. "31.2." - ungueltige Angabe ueberspringen
            }
        }
        return teile;
    }

    private static Teil teil(Matcher m, LocalDate heute, Richtung richtung) {
        if (m.group("iso") != null) {
            return new Punkt(LocalDate.parse(m.group("iso")), true);
        }
        if (m.group("dTag") != null) {
            String jahr = m.group("dJahr") != null ? m.group("dJahr") : m.group("dJahrB");
            return tag(Integer.parseInt(m.group("dTag")), Integer.parseInt(m.group("dMonat")), jahr(jahr), heute,
                    richtung);
        }
        if (m.group("nTag") != null) {
            return tag(Integer.parseInt(m.group("nTag")), monat(m.group("nMonat")), jahr(m.group("nJahr")), heute,
                    richtung);
        }
        if (m.group("nurTag") != null) {
            int tag = Integer.parseInt(m.group("nurTag"));
            return tag >= 1 && tag <= 31 ? new NurTag(tag) : null;
        }
        if (m.group("q1") != null || m.group("q2") != null || m.group("q3") != null) {
            int quartal = m.group("q1") != null ? Integer.parseInt(m.group("q1"))
                    : m.group("q2") != null ? Integer.parseInt(m.group("q2")) : ORDNUNGSZAHLEN.get(m.group("q3"));
            return quartal(quartal, jahr(m.group("qJahr")), heute, richtung);
        }
        if (m.group("qMod") != null) {
            LocalDate start = quartalsbeginn(heute).plusMonths(3L * versatz(m.group("qMod")));
            return spanne(start, start.plusMonths(3).minusDays(1), heute, richtung);
        }
        if (m.group("mName") != null) {
            return monatsname(monat(m.group("mName")), jahr(m.group("mJahr")), heute, richtung);
        }
        if (m.group("mMod") != null || m.group("vormonat") != null) {
            YearMonth monat = YearMonth.from(heute).plusMonths(m.group("vormonat") != null ? -1 : versatz(m.group("mMod")));
            return spanne(monat.atDay(1), monat.atEndOfMonth(), heute, richtung);
        }
        if (m.group("wMod") != null) {
            return woche(versatz(m.group("wMod")), heute, richtung);
        }
        if (m.group("we") != null) {
            LocalDate samstag = richtung == Richtung.ZUKUNFT
                    ? heute.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
                    : heute.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY));
            if (m.group("weMod") != null && !m.group("weMod").equals("diese") && !samstag.isAfter(heute)) {
                samstag = samstag.plusWeeks(1);
            }
            return spanne(samstag, samstag.plusDays(1), heute, richtung);
        }
        if (m.group("jMod") != null || m.group("vorjahr") != null) {
            int jahr = heute.getYear() + (m.group("vorjahr") != null ? -1 : versatz(m.group("jMod")));
            return spanne(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31), heute, richtung);
        }
        if (m.group("rel") != null) {
            return new Punkt(switch (m.group("rel")) {
                case "morgen" -> heute.plusDays(1);
                case "uebermorgen" -> heute.plusDays(2);
                case "gestern" -> heute.minusDays(1);
                case "vorgestern" -> heute.minusDays(2);
                default -> heute;
            }, false);
        }
        if (m.group("wt") != null) {
            return wochentag(wochentag(m.group("wt")), m.group("wtMod"), heute, richtung);
        }
        if (m.group("anzahl") != null) {
            return dauer(m.group("anzahl"), m.group("einheit"));
        }
        if (m.group("jahr") != null) {
            int jahr = Integer.parseInt(m.group("jahr"));
            return spanne(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31), heute, richtung);
        }
        if (m.group("bis") != null) {
            return new Bis();
        }
        if (m.group("strich") != null) {
            return new Strich();
        }
        return new Ab();
    }

    // ---------- Teile zu einer Angabe zusammensetzen ----------

    private static Zeitangabe kombiniere(List<Teil> teile, LocalDate heute, Richtung richtung) {
        Dauer dauer = teile.stream().filter(Dauer.class::isInstance).map(Dauer.class::cast).findFirst().orElse(null);
        Period periode = dauer == null ? null : dauer.periode();

        // 1. Bereich: "3.3. bis 5.3.", "3.-5.3.", "Montag bis Mittwoch", "Januar bis März", "bis Freitag"
        for (int i = 0; i < teile.size(); i++) {
            Teil trenner = teile.get(i);
            if (!(trenner instanceof Bis) && !(trenner instanceof Strich)) {
                continue;
            }
            Teil davor = i > 0 ? teile.get(i - 1) : null;
            Teil danach = i + 1 < teile.size() ? teile.get(i + 1) : null;
            LocalDate ende = danach instanceof Punkt p ? p.tag() : danach instanceof Spanne s ? s.bis() : null;
            if (ende == null) {
                continue;
            }
            if (davor instanceof Punkt start) {
                LocalDate von = start.tag();
                LocalDate bis = ende;
                if (bis.isBefore(von) && danach instanceof Punkt p && !p.mitJahr()) {
                    bis = bis.plusYears(1); // "20.12. bis 5.1."
                }
                return new Zeitangabe(von, bis, periode);
            }
            if (davor instanceof Spanne start) {
                return new Zeitangabe(start.von(), ende, periode);
            }
            if (davor instanceof NurTag tag) {
                LocalDate von = tagImMonat(ende, tag.tag());
                if (von != null && von.isAfter(ende)) {
                    von = tagImMonat(ende.minusMonths(1), tag.tag()); // "28. bis 3. März"
                }
                if (von != null) {
                    return new Zeitangabe(von, ende, periode);
                }
            }
            if (trenner instanceof Bis && !(davor instanceof Punkt) && richtung == Richtung.ZUKUNFT) {
                return new Zeitangabe(heute, ende, periode); // "bis Freitag"
            }
        }

        Teil erstes = teile.stream().filter(t -> t instanceof Punkt || t instanceof Spanne).findFirst().orElse(null);
        boolean ab = false;
        if (erstes != null) {
            int index = teile.indexOf(erstes);
            ab = index > 0 && teile.get(index - 1) instanceof Ab;
        }

        // 2. Start und Dauer: "ab morgen für 3 Tage", "nächste Woche für 2 Tage"
        if (erstes != null && periode != null) {
            LocalDate von = erstes instanceof Punkt p ? p.tag() : ((Spanne) erstes).von();
            return new Zeitangabe(von, von.plus(periode).minusDays(1), periode);
        }
        // 3. Zeitraum oder einzelner Tag
        if (erstes instanceof Spanne s) {
            return ab ? new Zeitangabe(s.von(), richtung == Richtung.VERGANGENHEIT ? heute : null, null)
                    : new Zeitangabe(s.von(), s.bis(), null);
        }
        if (erstes instanceof Punkt p) {
            if (ab) {
                return new Zeitangabe(p.tag(), richtung == Richtung.VERGANGENHEIT ? heute : null, null);
            }
            return new Zeitangabe(p.tag(), p.tag(), null);
        }
        // 4. nur eine Dauer: "für 4 Tage"
        return periode == null ? Zeitangabe.KEINE : new Zeitangabe(null, null, periode);
    }

    // ---------- Hilfen ----------

    private static Punkt tag(int tag, int monat, Integer jahr, LocalDate heute, Richtung richtung) {
        if (jahr != null) {
            return new Punkt(LocalDate.of(jahr, monat, tag), true);
        }
        LocalDate datum = LocalDate.of(heute.getYear(), monat, tag);
        if (richtung == Richtung.ZUKUNFT && datum.isBefore(heute)) {
            datum = LocalDate.of(heute.getYear() + 1, monat, tag);
        } else if (richtung == Richtung.VERGANGENHEIT && datum.isAfter(heute)) {
            datum = LocalDate.of(heute.getYear() - 1, monat, tag);
        }
        return new Punkt(datum, false);
    }

    private static Spanne monatsname(int monat, Integer jahr, LocalDate heute, Richtung richtung) {
        int j = jahr != null ? jahr : heute.getYear();
        if (jahr == null && richtung == Richtung.ZUKUNFT && monat < heute.getMonthValue()) {
            j++;
        } else if (jahr == null && richtung == Richtung.VERGANGENHEIT && monat > heute.getMonthValue()) {
            j--;
        }
        YearMonth ym = YearMonth.of(j, monat);
        return spanne(ym.atDay(1), ym.atEndOfMonth(), heute, richtung);
    }

    private static Spanne quartal(int quartal, Integer jahr, LocalDate heute, Richtung richtung) {
        int j = jahr != null ? jahr : heute.getYear();
        int aktuelles = heute.get(IsoFields.QUARTER_OF_YEAR);
        if (jahr == null && richtung == Richtung.ZUKUNFT && quartal < aktuelles) {
            j++;
        } else if (jahr == null && richtung == Richtung.VERGANGENHEIT && quartal > aktuelles) {
            j--;
        }
        LocalDate start = LocalDate.of(j, (quartal - 1) * 3 + 1, 1);
        return spanne(start, start.plusMonths(3).minusDays(1), heute, richtung);
    }

    private static LocalDate quartalsbeginn(LocalDate tag) {
        return LocalDate.of(tag.getYear(), (tag.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1, 1);
    }

    /**
     * Woche: Fuer die Suche (Zukunft) Montag bis Freitag - Baustellen arbeiten werktags, wie die Schaltflaeche
     * "Nächste Woche" im Chat. Fuer Auswertungen die ganze Woche (Montag bis Sonntag).
     */
    private static Spanne woche(int versatz, LocalDate heute, Richtung richtung) {
        LocalDate montag = heute.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(versatz);
        boolean werktage = richtung == Richtung.ZUKUNFT && versatz >= 0;
        LocalDate ende = werktage ? montag.plusDays(4) : montag.plusDays(6);
        if (werktage && versatz == 0 && heute.isAfter(ende)) {
            ende = montag.plusDays(6); // "diese Woche" am Wochenende: bis Sonntag
        }
        return spanne(montag, ende, heute, richtung);
    }

    private static Punkt wochentag(DayOfWeek tag, String modifikator, LocalDate heute, Richtung richtung) {
        String mod = modifikator == null ? "" : modifikator;
        if (mod.startsWith("uebernaechste")) {
            return new Punkt(heute.with(TemporalAdjusters.next(tag)).plusWeeks(1), false);
        }
        if (mod.startsWith("naechste") || mod.startsWith("kommende")) {
            return new Punkt(heute.with(TemporalAdjusters.next(tag)), false);
        }
        if (!mod.isEmpty()) {
            return new Punkt(heute.with(TemporalAdjusters.previous(tag)), false);
        }
        return new Punkt(heute.with(richtung == Richtung.ZUKUNFT
                ? TemporalAdjusters.nextOrSame(tag) : TemporalAdjusters.previousOrSame(tag)), false);
    }

    private static Dauer dauer(String anzahlText, String einheit) {
        int anzahl = ZAHLWOERTER.containsKey(anzahlText) ? ZAHLWOERTER.get(anzahlText) : Integer.parseInt(anzahlText);
        if (anzahl < 1) {
            return null;
        }
        Period periode = einheit.startsWith("tag") ? Period.ofDays(anzahl)
                : einheit.startsWith("woche") ? Period.ofWeeks(anzahl) : Period.ofMonths(anzahl);
        int tage = periode.getMonths() * 30 + periode.getDays();
        return tage > MAX_DAUER_TAGE ? null : new Dauer(periode);
    }

    /**
     * Zeitraum; in der Zukunft beginnt er fruehestens heute ("diese Woche" am Mittwoch: ab Mittwoch).
     */
    private static Spanne spanne(LocalDate von, LocalDate bis, LocalDate heute, Richtung richtung) {
        if (richtung == Richtung.ZUKUNFT && von.isBefore(heute) && !bis.isBefore(heute)) {
            return new Spanne(heute, bis);
        }
        return new Spanne(von, bis);
    }

    /** -1 fuer "letzte", +1 fuer "naechste", +2 fuer "uebernaechste", 0 fuer "diese". */
    private static int versatz(String modifikator) {
        if (modifikator.startsWith("uebernaechste")) {
            return 2;
        }
        if (modifikator.startsWith("naechste") || modifikator.startsWith("kommende")) {
            return 1;
        }
        return modifikator.startsWith("diese") ? 0 : -1;
    }

    private static Integer jahr(String text) {
        if (text == null) {
            return null;
        }
        int jahr = Integer.parseInt(text);
        return text.length() == 2 ? 2000 + jahr : jahr;
    }

    private static int monat(String name) {
        String n = name.length() > 3 && !MONATSNUMMERN.containsKey(name) ? name.substring(0, 3) : name;
        Integer monat = MONATSNUMMERN.get(n);
        if (monat == null) {
            throw new NumberFormatException(name);
        }
        return monat;
    }

    private static DayOfWeek wochentag(String name) {
        return switch (name) {
            case "montag" -> DayOfWeek.MONDAY;
            case "dienstag" -> DayOfWeek.TUESDAY;
            case "mittwoch" -> DayOfWeek.WEDNESDAY;
            case "donnerstag" -> DayOfWeek.THURSDAY;
            case "freitag" -> DayOfWeek.FRIDAY;
            case "samstag" -> DayOfWeek.SATURDAY;
            default -> DayOfWeek.SUNDAY;
        };
    }

    private static LocalDate tagImMonat(LocalDate monat, int tag) {
        YearMonth ym = YearMonth.from(monat);
        return tag <= ym.lengthOfMonth() ? ym.atDay(tag) : null;
    }
}
