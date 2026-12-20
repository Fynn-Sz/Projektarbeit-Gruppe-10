package de.projektarbeit.maschinenverleih.chat;

/**
 * Was der Hilfe-Assistent tun soll. Jede Aktion hat genau einen {@link ChatHandler}.
 * Schaltflaechen im Chat schicken die Aktion direkt mit, Freitext ordnet die {@link AbsichtsErkennung} zu.
 */
public enum ChatAktion {

    /** Begruessung, aktuelle Hinweise und Startvorschlaege (auch fuer Dank, Abschied, Unverstandenes). */
    START,

    /** Gefuehrte Suche nach freien Maschinen: Kategorie, Standort, Zeitraum, dann die Treffer. */
    MASCHINE_SUCHEN,

    /** Liste der haeufigen Fragen, die der Benutzer sehen darf. */
    THEMEN,

    /** Antwort auf eine haeufige Frage (Parameter "thema"). */
    FAQ,

    /** Unverbindliche Preisschaetzung fuer eine Maschine oder Kategorie und eine Mietdauer. */
    PREIS,

    /** Daten einer Maschine (Baujahr, Hersteller, Standort ...). */
    MASCHINEN_INFO,

    /** Status von Reservierungen: Kunden nur die eigenen, Mitarbeiter eine bestimmte Nummer. */
    RESERVIERUNGEN,

    /** Mitarbeiter: offene Anfragen der Kunden (Zahl und die am laengsten wartenden). */
    OFFENE_ANFRAGEN,

    /** Mitarbeiter: Auswertung der Reservierungen eines Zeitraums als Tabelle, mit Excel-Download. */
    AUSWERTUNG,

    /** Verweis auf das Formular zum Melden eines Anliegens bzw. Anlegen eines Tickets (legt selbst nichts an). */
    TICKET_MELDEN,

    /** Status offener eigener Anliegen (Kunde) bzw. Arbeitsliste der dringendsten offenen Tickets (Mitarbeiter). */
    TICKETS
}
