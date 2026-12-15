package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.dto.KategorieResponse;
import de.projektarbeit.maschinenverleih.dto.StandortResponse;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Ordnet Freitext einer Aktion zu - regelbasiert, ohne KI: Jede moegliche Absicht hat Stichwoerter mit Gewichten
 * (siehe {@link Stichwort}); es gewinnt die Absicht mit den meisten Punkten. Bei Gleichstand gewinnt die zuerst
 * gepruefte (Suche, dann FAQ in Katalogreihenfolge, dann Smalltalk). Unter {@value #MINDESTPUNKTE} Punkten
 * gilt die Frage als nicht verstanden.
 * <p>
 * Kategorien und Standorte kommen aus der Datenbank: "Ich brauche einen Bagger in Bielefeld" startet die Suche
 * mit beiden Angaben schon ausgefuellt. FAQ-Eintraege, die der Benutzer nicht sehen darf, werden gar nicht erst
 * geprueft.
 */
@Component
public class AbsichtsErkennung {

    static final int MINDESTPUNKTE = 2;
    static final int PUNKTE_KATEGORIE = 3;
    static final int PUNKTE_STANDORT = 2;

    private static final List<Stichwort> SUCHE = Stichwort.liste(
            "such* find* miet* leih* ausleih* verfuegbar* =frei =freie* brauch*:1 benoetig*:1 maschine*:1 "
                    + "geraet*:1 reservier*:1");
    private static final List<Stichwort> THEMEN = Stichwort.liste("faq:3 themen thema haeufig* fragen:1 uebersicht:1");
    private static final List<Stichwort> HILFE = Stichwort.liste("hilfe help menue start optionen kannst helfen:1");
    private static final List<Stichwort> DANK = Stichwort.liste("danke:3 dank dankeschoen:3 merci thx super:1 toll:1");
    private static final List<Stichwort> ABSCHIED = Stichwort.liste("tschuess:3 ciao:3 bye:3 wiedersehen:3");
    private static final List<Stichwort> GRUSS = Stichwort.liste(
            "hallo hi hey moin servus gruess* guten:1 tag:1 morgen:1 abend:1");

    private final FaqKatalog katalog;
    private final KategorieService kategorieService;
    private final StandortService standortService;

    public AbsichtsErkennung(FaqKatalog katalog, KategorieService kategorieService, StandortService standortService) {
        this.katalog = katalog;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
    }

    /** Was moechte der Benutzer? Leerer Text ergibt die Begruessung. */
    public Absicht erkenne(String text, ChatBenutzer benutzer) {
        List<String> woerter = TextNormalisierer.woerter(text);
        if (woerter.isEmpty()) {
            return new Absicht(ChatAktion.START, Map.of());
        }

        var kandidaten = new ArrayList<Kandidat>();
        kandidaten.add(suche(woerter));
        for (FaqEintrag eintrag : katalog.sichtbarFuer(benutzer)) {
            kandidaten.add(new Kandidat(new Absicht(ChatAktion.FAQ, Map.of(FaqHandler.THEMA, eintrag.id())),
                    Stichwort.punkte(eintrag.stichwoerter(), woerter)));
        }
        kandidaten.add(new Kandidat(new Absicht(ChatAktion.THEMEN, Map.of()), Stichwort.punkte(THEMEN, woerter)));
        kandidaten.add(start(StartHandler.HILFE, HILFE, woerter));
        kandidaten.add(start(StartHandler.DANK, DANK, woerter));
        kandidaten.add(start(StartHandler.ABSCHIED, ABSCHIED, woerter));
        kandidaten.add(start(StartHandler.GRUSS, GRUSS, woerter));

        Kandidat bester = kandidaten.getFirst();
        for (Kandidat kandidat : kandidaten) {
            if (kandidat.punkte() > bester.punkte()) {
                bester = kandidat;
            }
        }
        return bester.punkte() >= MINDESTPUNKTE
                ? bester.absicht()
                : new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, StartHandler.UNKLAR));
    }

    private Kandidat suche(List<String> woerter) {
        int punkte = Stichwort.punkte(SUCHE, woerter);
        var parameter = new HashMap<String, String>();
        List<Long> kategorien = passende(kategorieService.alle(), KategorieResponse::id,
                kategorie -> List.of(kategorie.name()), woerter);
        if (!kategorien.isEmpty()) {
            punkte += PUNKTE_KATEGORIE;
            if (kategorien.size() == 1) {
                parameter.put(MaschinenSucheHandler.KATEGORIE, kategorien.getFirst().toString());
            }
        }
        List<Long> standorte = passende(standortService.alle(), StandortResponse::id,
                standort -> standort.ort() == null ? List.of(standort.name()) : List.of(standort.name(), standort.ort()),
                woerter);
        if (!standorte.isEmpty()) {
            punkte += PUNKTE_STANDORT;
            if (standorte.size() == 1) {
                parameter.put(MaschinenSucheHandler.STANDORT, standorte.getFirst().toString());
            }
        }
        return new Kandidat(new Absicht(ChatAktion.MASCHINE_SUCHEN, parameter), punkte);
    }

    private static Kandidat start(String anlass, List<Stichwort> stichwoerter, List<String> woerter) {
        return new Kandidat(new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, anlass)),
                Stichwort.punkte(stichwoerter, woerter));
    }

    /** IDs aller Eintraege, deren Name (oder Ort) im Text vorkommt. */
    private static <T> List<Long> passende(List<T> eintraege, Function<T, Long> id, Function<T, List<String>> namen,
            List<String> woerter) {
        var treffer = new ArrayList<Long>();
        for (T eintrag : eintraege) {
            boolean passt = namen.apply(eintrag).stream()
                    .flatMap(name -> TextNormalisierer.woerter(name).stream())
                    .filter(namensWort -> namensWort.length() >= 4) // "und", "am" usw. zaehlen nicht
                    .anyMatch(namensWort -> woerter.stream().anyMatch(wort -> nennt(wort, namensWort)));
            if (passt && !treffer.contains(id.apply(eintrag))) {
                treffer.add(id.apply(eintrag));
            }
        }
        return treffer;
    }

    /**
     * Nennt das Wort aus dem Freitext den Namen? Auch mit Tippfehler, in der Mehrzahl ("Radladern") und in
     * zusammengesetzten Woertern ("Minibagger", "Bühne" fuer "Arbeitsbühne").
     */
    static boolean nennt(String wort, String namensWort) {
        return Aehnlichkeit.gleich(wort, namensWort)
                || wort.startsWith(namensWort)
                || (namensWort.length() >= Stichwort.MIN_LAENGE_IM_WORT && wort.endsWith(namensWort))
                || (wort.length() >= Stichwort.MIN_LAENGE_IM_WORT && namensWort.endsWith(wort));
    }

    /** Erkannte Absicht: welche Aktion mit welchen Angaben. */
    public record Absicht(ChatAktion aktion, Map<String, String> parameter) {

        public Absicht {
            parameter = Map.copyOf(parameter);
        }
    }

    private record Kandidat(Absicht absicht, int punkte) {
    }
}
