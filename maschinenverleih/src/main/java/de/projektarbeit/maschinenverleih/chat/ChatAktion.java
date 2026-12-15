package de.projektarbeit.maschinenverleih.chat;

/**
 * Was der Hilfe-Assistent tun soll. Jede Aktion hat genau einen {@link ChatHandler}.
 * Schaltflaechen im Chat schicken die Aktion direkt mit, Freitext ordnet die {@link AbsichtsErkennung} zu.
 */
public enum ChatAktion {

    /** Begruessung und Startvorschlaege (auch fuer Dank, Abschied und nicht verstandene Fragen). */
    START,

    /** Gefuehrte Suche nach freien Maschinen: Kategorie, Standort, Zeitraum, dann die Treffer. */
    MASCHINE_SUCHEN,

    /** Liste der haeufigen Fragen, die der Benutzer sehen darf. */
    THEMEN,

    /** Antwort auf eine haeufige Frage (Parameter "thema"). */
    FAQ
}
