package de.projektarbeit.maschinenverleih.model;

public enum AuditAktion {
    ANGELEGT("Angelegt"),
    GEAENDERT("Geändert"),
    GELOESCHT("Gelöscht"),
    IMPORTIERT("Importiert"),
    EXPORTIERT("Exportiert"),
    // Sicherheitsereignisse rund um die Anmeldung (Tabelle "benutzer")
    ANMELDUNG_FEHLGESCHLAGEN("Anmeldung fehlgeschlagen"),
    KONTO_GESPERRT("Konto gesperrt"),
    PASSWORT_GEAENDERT("Passwort geändert"),
    ZUGRIFF_VERWEIGERT("Zugriff verweigert");

    // Anzeigename fuer die Weboberflaeche (in der API bleibt der Name der Konstante)
    private final String bezeichnung;

    AuditAktion(String bezeichnung) {
        this.bezeichnung = bezeichnung;
    }

    public String getBezeichnung() {
        return bezeichnung;
    }
}
