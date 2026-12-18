package de.projektarbeit.maschinenverleih.chat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Platzhalter in den Texten der haeufigen Fragen, z. B. "Wir haben {anzahl_maschinen} Maschinen." Der Assistent
 * setzt beim Antworten die aktuellen Werte aus der Datenbank ein - so stimmen Zahlen und Listen immer, ohne dass
 * jemand den Text anpassen muss.
 * <p>
 * Berechnet wird nur, was im Text vorkommt. Unbekannte Platzhalter lehnt schon die Pflegeseite ab
 * ({@link #unbekannte}); falls doch einer in der Datenbank steht, bleibt er unveraendert stehen.
 */
@Component
public class Platzhalter {

    /** Neu = in so vielen Tagen angelegt. */
    static final int NEU_TAGE = 30;
    static final int MAX_NEUE = 5;

    private static final Pattern MUSTER = Pattern.compile("\\{([a-z_]+)}");
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Alle Platzhalter mit Erklaerung - fuer die Pflegeseite. */
    public static final Map<String, String> ALLE;

    /** Namen in der Reihenfolge fuer die Anzeige. */
    public static final List<String> REIHENFOLGE;

    static {
        var alle = new LinkedHashMap<String, String>();
        alle.put("anzahl_maschinen", "Zahl der Maschinen (ohne „Außer Betrieb“)");
        alle.put("anzahl_verfuegbar", "Zahl der Maschinen mit Status „Verfügbar“");
        alle.put("anzahl_kategorien", "Zahl der Kategorien");
        alle.put("kategorien", "Namen aller Kategorien, z. B. „Bagger, Radlader und Verdichter“");
        alle.put("anzahl_standorte", "Zahl der Standorte");
        alle.put("standorte", "Namen aller Standorte");
        alle.put("neue_maschinen", "Maschinen, die in den letzten " + NEU_TAGE + " Tagen angelegt wurden (höchstens "
                + MAX_NEUE + ")");
        alle.put("heute", "Heutiges Datum, z. B. 17.12.2026");
        ALLE = Map.copyOf(alle);
        REIHENFOLGE = List.copyOf(alle.keySet());
    }

    private final MaschineRepository maschineRepository;
    private final KategorieService kategorieService;
    private final StandortService standortService;

    public Platzhalter(MaschineRepository maschineRepository, KategorieService kategorieService,
            StandortService standortService) {
        this.maschineRepository = maschineRepository;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
    }

    /** Namen der Platzhalter im Text, die es nicht gibt (fuer die Pruefung beim Speichern). */
    public static Set<String> unbekannte(String text) {
        var unbekannt = new LinkedHashSet<String>();
        if (text != null) {
            Matcher m = MUSTER.matcher(text);
            while (m.find()) {
                if (!ALLE.containsKey(m.group(1))) {
                    unbekannt.add(m.group(1));
                }
            }
        }
        return unbekannt;
    }

    /** Ersetzer fuer eine Antwort: Jeder Wert wird hoechstens einmal berechnet. */
    public Function<String, String> fuer(LocalDate heute) {
        var werte = new HashMap<String, String>();
        return text -> ersetze(text, name -> werte.computeIfAbsent(name, n -> wert(n, heute)));
    }

    private static String ersetze(String text, Function<String, String> wert) {
        if (text == null || text.indexOf('{') < 0) {
            return text;
        }
        Matcher m = MUSTER.matcher(text);
        var ergebnis = new StringBuilder();
        while (m.find()) {
            String ersatz = ALLE.containsKey(m.group(1)) ? wert.apply(m.group(1)) : m.group();
            m.appendReplacement(ergebnis, Matcher.quoteReplacement(ersatz));
        }
        m.appendTail(ergebnis);
        return ergebnis.toString();
    }

    private String wert(String name, LocalDate heute) {
        return switch (name) {
            case "anzahl_maschinen" -> String.valueOf(maschineRepository.countByStatusNot(MaschinenStatus.AUSSER_BETRIEB));
            case "anzahl_verfuegbar" -> String.valueOf(maschineRepository.countByStatus(MaschinenStatus.VERFUEGBAR));
            case "anzahl_kategorien" -> String.valueOf(kategorieService.alle().size());
            case "kategorien" -> aufzaehlung(kategorieService.alle().stream().map(k -> k.name()).toList());
            case "anzahl_standorte" -> String.valueOf(standortService.alle().size());
            case "standorte" -> aufzaehlung(standortService.alle().stream()
                    .map(s -> s.ort() == null || s.ort().isBlank() || s.name().contains(s.ort())
                            ? s.name() : s.name() + " (" + s.ort() + ")")
                    .toList());
            case "neue_maschinen" -> neueMaschinen(heute);
            case "heute" -> heute.format(DATUM);
            default -> "{" + name + "}";
        };
    }

    private String neueMaschinen(LocalDate heute) {
        var neue = maschineRepository.neueSeit(heute.minusDays(NEU_TAGE).atStartOfDay());
        if (neue.isEmpty()) {
            return "zurzeit keine";
        }
        var namen = new ArrayList<String>();
        neue.stream().limit(MAX_NEUE).forEach(m -> namen.add(m.getBezeichnung() + " (" + m.getKategorie().getName()
                + ", " + m.getStandort().getName() + ")"));
        String text = aufzaehlung(namen);
        return neue.size() > MAX_NEUE ? text + " und " + (neue.size() - MAX_NEUE) + " weitere" : text;
    }

    /** "A", "A und B", "A, B und C"; leer: "keine". */
    static String aufzaehlung(List<String> teile) {
        if (teile.isEmpty()) {
            return "keine";
        }
        if (teile.size() == 1) {
            return teile.getFirst();
        }
        return String.join(", ", teile.subList(0, teile.size() - 1)) + " und " + teile.getLast();
    }
}
