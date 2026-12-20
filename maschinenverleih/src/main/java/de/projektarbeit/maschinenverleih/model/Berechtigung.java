package de.projektarbeit.maschinenverleih.model;

/**
 * Einzelne Berechtigungen (Rechte) im Maschinenverleih - die kleinste Einheit des Rollensystems.
 * <p>
 * Geprueft wird im Code immer eine Berechtigung, nie direkt eine Rolle (SecurityConfig: hasAuthority(...),
 * ZugriffsPruefung, @PreAuthorize). Welche Rolle welche Berechtigungen hat, steht an genau einer Stelle:
 * im Enum {@link Rolle}. Eine neue Rolle braucht deshalb nur eine neue Zeile dort (Role-Based Access Control:
 * Benutzer -> Rolle -> Berechtigungen).
 * <p>
 * Der Name der Konstante ist zugleich die Authority in Spring Security, z. B. "STAMMDATEN_BEARBEITEN".
 */
public enum Berechtigung {

    /** Maschinen- und Kundenliste ansehen. */
    STAMMDATEN_LESEN,

    /** Maschinen und Kunden anlegen, aendern, loeschen, per Excel importieren; Excel-Vorlagen. */
    STAMMDATEN_BEARBEITEN,

    /** Aenderungshistorie (Audit-Trail) einzelner Maschinen und Kunden ansehen. */
    HISTORIE_LESEN,

    /** Reservierungen ALLER Kunden ansehen. */
    RESERVIERUNGEN_ALLE_LESEN,

    /** Fuer jeden Kunden reservieren und jede Reservierung stornieren. */
    RESERVIERUNGEN_ALLE_BEARBEITEN,

    /** Reservierungsanfragen von Kunden bestaetigen oder (mit Begruendung) ablehnen. */
    RESERVIERUNGEN_FREIGEBEN,

    /** Nur fuer sich selbst reservieren, nur eigene Reservierungen sehen und stornieren. */
    RESERVIERUNGEN_EIGENE,

    /** Die eigenen Kundendaten ansehen ("Meine Daten"). */
    EIGENE_KUNDENDATEN,

    /** Benutzerkonten anlegen, aendern, (de)aktivieren und Rollen vergeben. */
    BENUTZER_VERWALTEN,

    /** REST-API und Swagger-Oberflaeche. */
    API_NUTZEN,

    /** Abrechnungsexport (Excel) fuer einen Zeitraum erstellen. */
    ABRECHNUNG_EXPORTIEREN,

    /** Hilfe-Assistent pflegen: haeufige Fragen, eigene Begriffe (Synonyme) und befristete Hinweise. */
    CHAT_PFLEGEN,

    /** Kunde: eigene Anliegen melden, ansehen, beantworten und geloeste wieder oeffnen. */
    TICKETS_EIGENE,

    /** Alle Tickets und internen Vorgaenge ansehen. */
    TICKETS_ALLE_LESEN,

    /**
     * Tickets anlegen (auch fuer Kunden und interne Vorgaenge), uebernehmen, zuweisen, Prioritaet aendern,
     * Kunden antworten, interne Notizen schreiben, loesen, schliessen und wieder oeffnen.
     */
    TICKETS_ALLE_BEARBEITEN
}
