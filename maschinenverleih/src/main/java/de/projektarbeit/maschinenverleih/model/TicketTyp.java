package de.projektarbeit.maschinenverleih.model;

import java.util.Arrays;
import java.util.List;

/**
 * Vorgangsarten im Ticketsystem (US 17): fuenf Anliegenarten fuer Kunden und Mitarbeiter sowie zwei
 * rein interne Vorgangsarten fuer Mitarbeiter (Rueckgabe-Abweichung und Werkstattauftrag).
 */
public enum TicketTyp {

    STOERUNG("Störung / Ausfall",
            "Eine gemietete Maschine funktioniert nicht oder ist ausgefallen.",
            "Störung melden",
            "Seit wann? Was genau passiert? Was haben Sie schon versucht? Wo steht die Maschine?",
            false, true, true),

    SCHADEN("Schaden",
            "Es ist ein Schaden entstanden, z. B. durch einen Unfall.",
            "Schaden melden",
            "Wann und wie ist der Schaden entstanden? Welche Teile sind betroffen? Gibt es Schäden an fremdem Eigentum?",
            false, true, true),

    REKLAMATION("Reklamation",
            "Die Maschine war bei der Übergabe mangelhaft oder entsprach nicht der Bestellung.",
            "Reklamation melden",
            "Was war bei der Übergabe mangelhaft oder entsprach nicht Ihrer Reservierung?",
            false, true, false),

    RECHNUNG("Rechnungsfrage",
            "Frage oder Einspruch zu einer Rechnung oder einem Preis.",
            "Rechnungsfrage stellen",
            "Um welche Reservierung, welchen Zeitraum oder welchen Betrag geht es?",
            false, false, false),

    FRAGE("Allgemeine Frage",
            "Fragen zu Bedienung, Sicherheit oder zum Ablauf.",
            "Allgemeine Frage stellen",
            "Wie können wir Ihnen weiterhelfen?",
            false, false, false),

    RUECKGABE("Rückgabe-Abweichung",
            "Bei der Rücknahme festgestellt: Schaden, fehlendes Zubehör, Reinigung, Tank.",
            "Rückgabe-Abweichung erfassen",
            "Was wurde bei der Rücknahme festgestellt (Schaden, fehlendes Zubehör, Reinigung, Tankstand)?",
            true, false, false),

    WERKSTATT("Werkstattauftrag",
            "Reparatur, Wartung oder Prüfung einer Maschine.",
            "Werkstattauftrag anlegen",
            "Welche Reparatur, Wartung oder Prüfung steht an? Aktuelle Betriebsstunden oder Auffälligkeiten nennen.",
            true, false, false);

    private static final List<TicketTyp> KUNDEN_TYPEN = Arrays.stream(values())
            .filter(t -> !t.nurIntern)
            .toList();

    private static final List<TicketTyp> INTERNE_TYPEN = Arrays.stream(values())
            .filter(t -> t.nurIntern)
            .toList();

    private final String bezeichnung;
    private final String kurzbeschreibung;
    private final String formularTitel;
    private final String beschreibungsHinweis;
    private final boolean nurIntern;
    private final boolean mitPrioritaetsfragen;
    private final boolean mitNotfallhinweis;

    TicketTyp(String bezeichnung, String kurzbeschreibung, String formularTitel, String beschreibungsHinweis,
            boolean nurIntern, boolean mitPrioritaetsfragen, boolean mitNotfallhinweis) {
        this.bezeichnung = bezeichnung;
        this.kurzbeschreibung = kurzbeschreibung;
        this.formularTitel = formularTitel;
        this.beschreibungsHinweis = beschreibungsHinweis;
        this.nurIntern = nurIntern;
        this.mitPrioritaetsfragen = mitPrioritaetsfragen;
        this.mitNotfallhinweis = mitNotfallhinweis;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }

    public String getKurzbeschreibung() {
        return kurzbeschreibung;
    }

    public String getFormularTitel() {
        return formularTitel;
    }

    public String getBeschreibungsHinweis() {
        return beschreibungsHinweis;
    }

    /** Nur von Mitarbeitern anlegbar (RUECKGABE und WERKSTATT). */
    public boolean nurIntern() {
        return nurIntern;
    }

    /** Beim Kunden erscheinen die zwei Ja/Nein-Fragen zur Berechnung der Prioritaet. */
    public boolean mitPrioritaetsfragen() {
        return mitPrioritaetsfragen;
    }

    /** Zeigt den Notfallhinweis (Notruf 112 und Telefonnummer). */
    public boolean mitNotfallhinweis() {
        return mitNotfallhinweis;
    }

    public static List<TicketTyp> kundenTypen() {
        return KUNDEN_TYPEN;
    }

    public static List<TicketTyp> interneTypen() {
        return INTERNE_TYPEN;
    }
}
