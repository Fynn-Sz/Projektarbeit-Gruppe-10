package de.projektarbeit.maschinenverleih.web;

/** Formular "Passwort ändern". Die Werte erscheinen nie in Logs ({@link #toString()}). */
public class PasswortAendernFormular {

    private String altesPasswort;
    private String neuesPasswort;
    private String neuesPasswortWiederholung;

    public String getAltesPasswort() {
        return altesPasswort;
    }

    public void setAltesPasswort(String altesPasswort) {
        this.altesPasswort = altesPasswort;
    }

    public String getNeuesPasswort() {
        return neuesPasswort;
    }

    public void setNeuesPasswort(String neuesPasswort) {
        this.neuesPasswort = neuesPasswort;
    }

    public String getNeuesPasswortWiederholung() {
        return neuesPasswortWiederholung;
    }

    public void setNeuesPasswortWiederholung(String neuesPasswortWiederholung) {
        this.neuesPasswortWiederholung = neuesPasswortWiederholung;
    }

    @Override
    public String toString() {
        return "PasswortAendernFormular[geschuetzt]";
    }
}
