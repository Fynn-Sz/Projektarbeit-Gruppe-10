package de.projektarbeit.maschinenverleih.chat;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Ein Teil einer Antwort des Hilfe-Assistenten. Der Browser (chat.js) baut daraus die Anzeige und setzt
 * jeden Text als reinen Text ein, nie als HTML - so kann kein eingeschleuster Code ausgefuehrt werden.
 * Im JSON steht die Art im Feld "typ", z. B. {"typ": "text", "absaetze": ["..."]}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "typ")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Baustein.Text.class, name = "text"),
        @JsonSubTypes.Type(value = Baustein.Liste.class, name = "liste"),
        @JsonSubTypes.Type(value = Baustein.Hinweis.class, name = "hinweis"),
        @JsonSubTypes.Type(value = Baustein.Karten.class, name = "karten"),
        @JsonSubTypes.Type(value = Baustein.Links.class, name = "links"),
        @JsonSubTypes.Type(value = Baustein.Zeitraum.class, name = "zeitraum"),
        @JsonSubTypes.Type(value = Baustein.Tabelle.class, name = "tabelle")
})
public sealed interface Baustein {

    /** Ein oder mehrere Absaetze Fliesstext. */
    record Text(List<String> absaetze) implements Baustein {
        public Text {
            absaetze = List.copyOf(absaetze);
        }
    }

    /** Aufzaehlung, z. B. Ablaufschritte. */
    record Liste(List<String> punkte, boolean nummeriert) implements Baustein {
        public Liste {
            punkte = List.copyOf(punkte);
        }
    }

    /** Hervorgehobener Hinweis, z. B. eine ungueltige Eingabe. */
    record Hinweis(String text) implements Baustein {
    }

    /** Suchtreffer als Karten. */
    record Karten(List<Karte> karten) implements Baustein {
        public Karten {
            karten = List.copyOf(karten);
        }
    }

    /** Links auf Seiten der Anwendung. */
    record Links(List<Verweis> links) implements Baustein {
        public Links {
            links = List.copyOf(links);
        }
    }

    /**
     * Kleines Formular mit erstem und letztem Miettag (Datumsangaben im ISO-Format JJJJ-MM-TT).
     *
     * @param min       fruehester waehlbarer Tag (heute)
     * @param max       spaetester waehlbarer Tag
     * @param von       Vorbelegung oder {@code null}
     * @param bis       Vorbelegung oder {@code null}
     * @param parameter bisherige Auswahl, die beim Absenden mitgeschickt wird (Kategorie, Standort)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Zeitraum(String min, String max, String von, String bis, Map<String, String> parameter)
            implements Baustein {
        public Zeitraum {
            parameter = Map.copyOf(parameter);
        }
    }

    /**
     * Tabelle, z. B. eine Auswertung. Die erste Spalte beschriftet die Zeile (Zeilenkopf), alle weiteren sind
     * Zahlen und stehen rechtsbuendig. Der Browser baut daraus eine echte HTML-Tabelle mit Beschriftung,
     * Spaltenkoepfen und Summenzeile - so koennen Screenreader Zeilen und Spalten zuordnen.
     *
     * @param titel  Beschriftung der Tabelle (caption)
     * @param spalten Spaltenkoepfe
     * @param zeilen  Datenzeilen, je ein Wert pro Spalte
     * @param summe   Summenzeile oder {@code null}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Tabelle(String titel, List<String> spalten, List<List<String>> zeilen, List<String> summe)
            implements Baustein {
        public Tabelle {
            spalten = List.copyOf(spalten);
            zeilen = zeilen.stream().map(List::copyOf).toList();
            summe = summe == null ? null : List.copyOf(summe);
            int breite = spalten.size();
            if (zeilen.stream().anyMatch(zeile -> zeile.size() != breite) || (summe != null && summe.size() != breite)) {
                throw new IllegalArgumentException("Jede Zeile braucht " + breite + " Werte");
            }
        }
    }

    /**
     * Eine Maschine als Karte.
     *
     * @param merkmale    kurze Zeilen, z. B. "Bagger · Bielefeld"
     * @param preis       hervorgehobener Betrag, z. B. "360,00 €"
     * @param preisDetail Erlaeuterung zum Betrag
     * @param aktion      Link zur Reservierung (oder null, wenn der Benutzer nicht reservieren darf)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Karte(String titel, List<String> merkmale, String preis, String preisDetail, Verweis aktion) {
        public Karte {
            merkmale = List.copyOf(merkmale);
        }
    }

    /**
     * Link auf eine Seite der Anwendung - immer eine relative Adresse, die mit "/" beginnt.
     *
     * @param zusatz    Text nur fuer Screenreader, macht den Linkzweck eindeutig (WCAG 2.4.4), z. B. der Maschinenname
     * @param download  {@code true}: Link laedt eine Datei herunter (z. B. Excel) statt eine Seite zu oeffnen
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Verweis(String text, String url, String zusatz, Boolean download) {

        public Verweis {
            // "//host" und "/\host" wuerden Browser als fremde Adresse lesen
            if (url == null || !url.startsWith("/") || url.startsWith("//") || url.contains("\\")) {
                throw new IllegalArgumentException("Nur Links innerhalb der Anwendung: " + url);
            }
            if (Boolean.FALSE.equals(download)) {
                download = null;
            }
        }

        public Verweis(String text, String url, String zusatz) {
            this(text, url, zusatz, null);
        }

        public Verweis(String text, String url) {
            this(text, url, null, null);
        }

        /** Link auf einen Datei-Download. */
        public static Verweis datei(String text, String url) {
            return new Verweis(text, url, null, true);
        }
    }
}
