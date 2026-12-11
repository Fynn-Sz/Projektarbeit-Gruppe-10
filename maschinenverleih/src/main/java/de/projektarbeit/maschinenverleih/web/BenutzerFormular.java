package de.projektarbeit.maschinenverleih.web;

import de.projektarbeit.maschinenverleih.dto.BenutzerAendernRequest;
import de.projektarbeit.maschinenverleih.dto.BenutzerAnlegenRequest;
import de.projektarbeit.maschinenverleih.dto.BenutzerResponse;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Formular "Benutzer anlegen/bearbeiten". Pruefregeln stehen in den Request-Records und im
 * BenutzerVerwaltungService. Passwoerter werden nie zurueck in die Seite geschrieben und erscheinen
 * nicht in Logs ({@link #toString()}).
 */
public class BenutzerFormular {

    private String benutzername;
    // Vorbelegung mit der Rolle mit den wenigsten Rechten
    private Rolle rolle = Rolle.KUNDE;
    private Long kundeId;
    private String passwort;
    private String passwortWiederholung;
    private boolean sperreAufheben;

    public static BenutzerFormular von(BenutzerResponse b) {
        var f = new BenutzerFormular();
        f.benutzername = b.benutzername();
        f.rolle = b.rolle();
        f.kundeId = b.kundeId();
        return f;
    }

    public BenutzerAnlegenRequest alsAnlegenRequest() {
        return new BenutzerAnlegenRequest(benutzername == null ? null : benutzername.trim(), rolle,
                rolle != null && rolle.brauchtKunde() ? kundeId : null, passwort, passwortWiederholung);
    }

    public BenutzerAendernRequest alsAendernRequest() {
        return new BenutzerAendernRequest(rolle, rolle != null && rolle.brauchtKunde() ? kundeId : null, passwort, passwortWiederholung,
                sperreAufheben);
    }

    /** Eingegebene Passwoerter sofort vergessen - sie werden nie zurueck in die Seite geschrieben. */
    public void passwoerterVergessen() {
        passwort = null;
        passwortWiederholung = null;
    }

    public String getBenutzername() { return benutzername; }
    public void setBenutzername(String benutzername) { this.benutzername = benutzername; }
    public Rolle getRolle() { return rolle; }
    public void setRolle(Rolle rolle) { this.rolle = rolle; }
    public Long getKundeId() { return kundeId; }
    public void setKundeId(Long kundeId) { this.kundeId = kundeId; }
    public String getPasswort() { return passwort; }
    public void setPasswort(String passwort) { this.passwort = passwort; }
    public String getPasswortWiederholung() { return passwortWiederholung; }
    public void setPasswortWiederholung(String passwortWiederholung) { this.passwortWiederholung = passwortWiederholung; }
    public boolean isSperreAufheben() { return sperreAufheben; }
    public void setSperreAufheben(boolean sperreAufheben) { this.sperreAufheben = sperreAufheben; }

    @Override
    public String toString() {
        return "BenutzerFormular[benutzername=" + benutzername + ", rolle=" + rolle + ", kundeId=" + kundeId
                + ", passwort=geschuetzt]";
    }
}
