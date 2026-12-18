package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import de.projektarbeit.maschinenverleih.model.ChatFaq;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Eine haeufige Frage, wie der Chat sie verwendet - unveraenderliche Kopie eines Eintrags der Tabelle chat_faq.
 *
 * @param id            Datenbank-ID als Text (wird als Parameter "thema" verschickt)
 * @param frage         Frage, wie sie als Schaltflaeche erscheint
 * @param antwort       Absaetze der Antwort (koennen Platzhalter wie {anzahl_maschinen} enthalten)
 * @param schritte      optionale Schritt-fuer-Schritt-Anleitung (nummerierte Liste)
 * @param links         Links auf passende Seiten der Anwendung
 * @param zielgruppen   Rollen, denen die Frage angeboten wird
 * @param aufStart      als Vorschlag beim Oeffnen des Chats anbieten
 * @param sucheAnbieten nach der Antwort "Maschine suchen" vorschlagen
 * @param stichwoerter  fuer die Freitext-Erkennung (siehe {@link Stichwort})
 */
public record FaqEintrag(String id, String frage, List<String> antwort, List<String> schritte,
        List<Baustein.Verweis> links, Set<Rolle> zielgruppen, boolean aufStart, boolean sucheAnbieten,
        List<Stichwort> stichwoerter) {

    /** Trennt Text und Adresse eines Links in der Pflege: "Offene Anfragen | /reservierungen?status=ANGEFRAGT". */
    public static final String LINK_TRENNER = "|";

    public FaqEintrag {
        antwort = List.copyOf(antwort);
        schritte = List.copyOf(schritte);
        links = List.copyOf(links);
        zielgruppen = zielgruppen.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(zielgruppen));
        stichwoerter = List.copyOf(stichwoerter);
    }

    /**
     * Aus der Datenbank. Fehlerhafte Zeilen (z. B. ein Link auf eine fremde Adresse) werden uebersprungen -
     * eigentlich verhindert das schon die Pruefung beim Speichern, aber Daten koennten auch per SQL kommen.
     */
    public static FaqEintrag von(ChatFaq faq) {
        var links = new ArrayList<Baustein.Verweis>();
        for (String zeile : zeilen(faq.getLinks())) {
            try {
                links.add(link(zeile));
            } catch (IllegalArgumentException e) {
                // ungueltige Zeile ueberspringen
            }
        }
        return new FaqEintrag(String.valueOf(faq.getId()), faq.getFrage().strip(), absaetze(faq.getAntwort()),
                zeilen(faq.getSchritte()), links, faq.getZielgruppen(), faq.isAufStart(), faq.isSucheAnbieten(),
                Stichwort.listeOhneFehler(faq.getStichwoerter()));
    }

    /** Wird die Frage dieser Rolle angeboten? Ohne bekannte Rolle: nein. */
    public boolean sichtbarFuer(ChatBenutzer benutzer) {
        return benutzer.rolle() != null && zielgruppen.contains(benutzer.rolle());
    }

    /** Antwort als Bausteine fuer den Chat; {@code platzhalter} setzt die aktuellen Werte ein. */
    public List<Baustein> alsBausteine(UnaryOperator<String> platzhalter) {
        var bausteine = new ArrayList<Baustein>();
        bausteine.add(new Baustein.Text(antwort.stream().map(platzhalter).toList()));
        if (!schritte.isEmpty()) {
            bausteine.add(new Baustein.Liste(schritte.stream().map(platzhalter).toList(), true));
        }
        if (!links.isEmpty()) {
            bausteine.add(new Baustein.Links(links));
        }
        return bausteine;
    }

    // ---------- Textformat der Pflegeseite ----------

    /** Absaetze: durch eine Leerzeile getrennt; Zeilenumbrueche innerhalb eines Absatzes werden zu Leerzeichen. */
    public static List<String> absaetze(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.replace("\r\n", "\n").replace('\r', '\n').split("\\n\\s*\\n"))
                .map(absatz -> absatz.strip().replaceAll("\\s*\\n\\s*", " "))
                .filter(absatz -> !absatz.isEmpty())
                .toList();
    }

    /** Eine Angabe pro Zeile, leere Zeilen zaehlen nicht. */
    public static List<String> zeilen(String text) {
        if (text == null) {
            return List.of();
        }
        return text.lines().map(String::strip).filter(zeile -> !zeile.isEmpty()).toList();
    }

    /**
     * Link-Zeile "Text | /adresse" lesen.
     *
     * @throws IllegalArgumentException mit verstaendlicher Meldung, wenn die Zeile nicht passt
     */
    public static Baustein.Verweis link(String zeile) {
        int trenner = zeile.lastIndexOf(LINK_TRENNER);
        if (trenner < 0) {
            throw new IllegalArgumentException("Link „" + zeile + "“: Bitte im Format „Text | /adresse“ angeben.");
        }
        String text = zeile.substring(0, trenner).strip();
        String adresse = zeile.substring(trenner + 1).strip();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("Link „" + zeile + "“: Der Linktext fehlt.");
        }
        try {
            return new Baustein.Verweis(text, adresse);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Link „" + zeile + "“: Nur Adressen innerhalb der Anwendung sind "
                    + "erlaubt, beginnend mit „/“ (z. B. /reservierungen).");
        }
    }
}
