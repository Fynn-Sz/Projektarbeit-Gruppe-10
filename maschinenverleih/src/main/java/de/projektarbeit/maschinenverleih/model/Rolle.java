package de.projektarbeit.maschinenverleih.model;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.API_NUTZEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.BENUTZER_VERWALTEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.CHAT_PFLEGEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.EIGENE_KUNDENDATEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.HISTORIE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Rolle eines Benutzerkontos. Gespeichert wird der Name der Konstante (Spalte benutzer.rolle).
 * <p>
 * Jede Rolle buendelt eine feste Menge von {@link Berechtigung}en - die Rechte-Matrix steht damit an genau
 * einer Stelle. Grundsatz: Jede Rolle bekommt nur, was sie fuer ihre Aufgabe braucht (Least Privilege,
 * Need-to-know). Erzwungen wird das serverseitig (SecurityConfig, ZugriffsPruefung, @PreAuthorize).
 */
public enum Rolle {

    /**
     * IT bzw. Geschaeftsleitung: alle Mitarbeiterrechte, als einzige Rolle Benutzerverwaltung und REST-API.
     * Bewusst OHNE die Kundenrechte - ein Administrator ist kein Kunde und hat keine "eigenen" Kundendaten.
     */
    ADMINISTRATOR("Administrator",
            "Alle Rechte – als einzige Rolle Benutzer und Rollen verwalten sowie REST-API nutzen.",
            EnumSet.complementOf(EnumSet.of(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN, TICKETS_EIGENE))),

    /**
     * Tagesgeschaeft: prueft und bestaetigt die Reservierungsanfragen der Kunden, bucht fuer Kunden am Telefon
     * oder Schalter, bearbeitet Kundenanliegen und interne Tickets, pflegt Maschinen und Kunden.
     */
    SACHBEARBEITUNG("Sachbearbeitung",
            "Tagesgeschäft: Reservierungsanfragen von Kunden bestätigen oder ablehnen, für jeden Kunden "
                    + "reservieren und stornieren, Anliegen von Kunden bearbeiten, Maschinen und Kunden pflegen, "
                    + "den Hilfe-Assistenten pflegen. Keine Benutzerverwaltung, keine Abrechnung.",
            EnumSet.of(STAMMDATEN_LESEN, STAMMDATEN_BEARBEITEN, HISTORIE_LESEN,
                    RESERVIERUNGEN_ALLE_LESEN, RESERVIERUNGEN_ALLE_BEARBEITEN, RESERVIERUNGEN_FREIGEBEN,
                    CHAT_PFLEGEN, TICKETS_ALLE_LESEN, TICKETS_ALLE_BEARBEITEN)),

    /** Controlling: sieht alles Abrechnungsrelevante, aendert aber nichts. */
    BUCHHALTUNG("Buchhaltung",
            "Nur lesen: Maschinen, Kunden und alle Reservierungen ansehen, Abrechnung als Excel exportieren. "
                    + "Ändert keine Daten.",
            EnumSet.of(STAMMDATEN_LESEN, RESERVIERUNGEN_ALLE_LESEN, ABRECHNUNG_EXPORTIEREN)),

    /** Kunde des Verleihs: ausschliesslich eigene Daten, Reservierungen und Anliegen. */
    KUNDE("Kunde",
            "Sieht nur die eigenen Kundendaten und Reservierungen, fragt Reservierungen nur für sich selbst "
                    + "an – die Sachbearbeitung bestätigt sie – und meldet Anliegen zu eigenen Reservierungen.",
            EnumSet.of(RESERVIERUNGEN_EIGENE, EIGENE_KUNDENDATEN, TICKETS_EIGENE));

    private final String bezeichnung;
    private final String beschreibung;
    private final Set<Berechtigung> berechtigungen;

    Rolle(String bezeichnung, String beschreibung, Set<Berechtigung> berechtigungen) {
        this.bezeichnung = bezeichnung;
        this.beschreibung = beschreibung;
        this.berechtigungen = Collections.unmodifiableSet(berechtigungen);
    }

    public String getBezeichnung() {
        return bezeichnung;
    }

    /** Kurzbeschreibung fuer das Benutzerformular. */
    public String getBeschreibung() {
        return beschreibung;
    }

    public Set<Berechtigung> getBerechtigungen() {
        return berechtigungen;
    }

    public boolean hat(Berechtigung berechtigung) {
        return berechtigungen.contains(berechtigung);
    }

    /** Konten dieser Rolle gehoeren genau einem Kunden (nur KUNDE). Alle anderen sind Mitarbeiter ohne Kundenbezug. */
    public boolean brauchtKunde() {
        return this == KUNDE;
    }
}
