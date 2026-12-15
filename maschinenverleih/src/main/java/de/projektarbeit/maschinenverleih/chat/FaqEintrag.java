package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import de.projektarbeit.maschinenverleih.model.Berechtigung;

/**
 * Eine haeufige Frage mit fester Antwort.
 *
 * @param id             kurzer, stabiler Schluessel (wird als Parameter "thema" verschickt)
 * @param frage          Frage, wie sie als Schaltflaeche erscheint
 * @param antwort        Absaetze der Antwort
 * @param schritte       optionale Schritt-fuer-Schritt-Anleitung (nummerierte Liste)
 * @param links          Links auf passende Seiten der Anwendung
 * @param berechtigungen wer den Eintrag sieht (mindestens eine davon); leer = alle Angemeldeten
 * @param aufStart       als Vorschlag beim Oeffnen des Chats anbieten
 * @param sucheAnbieten  nach der Antwort "Maschine suchen" vorschlagen
 * @param stichwoerter   fuer die Freitext-Erkennung (siehe {@link Stichwort})
 */
public record FaqEintrag(String id, String frage, List<String> antwort, List<String> schritte,
        List<Baustein.Verweis> links, Set<Berechtigung> berechtigungen, boolean aufStart, boolean sucheAnbieten,
        List<Stichwort> stichwoerter) {

    public FaqEintrag {
        antwort = List.copyOf(antwort);
        schritte = List.copyOf(schritte);
        links = List.copyOf(links);
        berechtigungen = Set.copyOf(berechtigungen);
        stichwoerter = List.copyOf(stichwoerter);
    }

    public boolean sichtbarFuer(ChatBenutzer benutzer) {
        return benutzer.darfEine(berechtigungen);
    }

    /** Antwort als Bausteine fuer den Chat. */
    public List<Baustein> alsBausteine() {
        var bausteine = new ArrayList<Baustein>();
        bausteine.add(new Baustein.Text(antwort));
        if (!schritte.isEmpty()) {
            bausteine.add(new Baustein.Liste(schritte, true));
        }
        if (!links.isEmpty()) {
            bausteine.add(new Baustein.Links(links));
        }
        return bausteine;
    }

    static Bauer neu(String id, String frage) {
        return new Bauer(id, frage);
    }

    /** Macht den Katalog lesbarer als ein Konstruktor mit neun Argumenten. */
    static final class Bauer {

        private final String id;
        private final String frage;
        private final List<String> antwort = new ArrayList<>();
        private final List<String> schritte = new ArrayList<>();
        private final List<Baustein.Verweis> links = new ArrayList<>();
        private final Set<Berechtigung> berechtigungen = EnumSet.noneOf(Berechtigung.class);
        private boolean aufStart;
        private boolean sucheAnbieten;
        private List<Stichwort> stichwoerter = List.of();

        private Bauer(String id, String frage) {
            this.id = id;
            this.frage = frage;
        }

        Bauer nurMit(Berechtigung... eineDavon) {
            berechtigungen.addAll(List.of(eineDavon));
            return this;
        }

        Bauer aufStart() {
            aufStart = true;
            return this;
        }

        Bauer sucheAnbieten() {
            sucheAnbieten = true;
            return this;
        }

        Bauer antwort(String... absaetze) {
            antwort.addAll(List.of(absaetze));
            return this;
        }

        Bauer schritte(String... anleitung) {
            schritte.addAll(List.of(anleitung));
            return this;
        }

        Bauer link(String text, String url) {
            links.add(new Baustein.Verweis(text, url));
            return this;
        }

        Bauer stichwoerter(String kurzschreibweise) {
            stichwoerter = Stichwort.liste(kurzschreibweise);
            return this;
        }

        FaqEintrag fertig() {
            return new FaqEintrag(id, frage, antwort, schritte, links, berechtigungen, aufStart, sucheAnbieten,
                    stichwoerter);
        }
    }
}
