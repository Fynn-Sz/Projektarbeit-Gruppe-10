package de.projektarbeit.maschinenverleih.model;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Benutzerkonto fuer die Anmeldung. Das Passwort liegt nur als BCrypt-Hash vor
 * und taucht weder in {@link #toString()} noch im Audit-Log auf.
 */
@Entity
@Table(name = "benutzer")
public class Benutzer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String benutzername;
    private String passwortHash;

    @Enumerated(EnumType.STRING)
    private Rolle rolle;

    /** Nur bei Rolle KUNDE gesetzt: genau ein Kunde je Konto (Spalte kunde_id, UNIQUE). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kunde_id")
    private Kunde kunde;

    private boolean aktiv = true;
    private int fehlversuche;
    private LocalDateTime gesperrtBis;
    private LocalDateTime passwortGeaendertAm;
    private LocalDateTime letzteAnmeldung;
    private LocalDateTime erstelltAm;

    protected Benutzer() {
    }

    /** @param kunde nur bei Rolle KUNDE, sonst {@code null} */
    public Benutzer(String benutzername, String passwortHash, Rolle rolle, Kunde kunde) {
        this.benutzername = benutzername;
        this.passwortHash = passwortHash;
        this.rolle = rolle;
        this.kunde = kunde;
    }

    @PrePersist
    void vorDemSpeichern() {
        LocalDateTime jetzt = LocalDateTime.now();
        erstelltAm = jetzt;
        if (passwortGeaendertAm == null) {
            passwortGeaendertAm = jetzt;
        }
    }

    /** Gesperrt, solange das Sperrende noch in der Zukunft liegt. */
    public boolean istGesperrt(LocalDateTime jetzt) {
        return gesperrtBis != null && gesperrtBis.isAfter(jetzt);
    }

    /** Es gab eine Sperre, die inzwischen abgelaufen ist (dann zaehlen die Fehlversuche neu). */
    public boolean sperreAbgelaufen(LocalDateTime jetzt) {
        return gesperrtBis != null && !gesperrtBis.isAfter(jetzt);
    }

    /** Neuen Passwort-Hash setzen (nie Klartext). */
    public void aenderePasswortHash(String neuerHash, LocalDateTime jetzt) {
        this.passwortHash = neuerHash;
        this.passwortGeaendertAm = jetzt;
    }

    public Long getId() {
        return id;
    }

    public String getBenutzername() {
        return benutzername;
    }

    public String getPasswortHash() {
        return passwortHash;
    }

    public Rolle getRolle() {
        return rolle;
    }

    /**
     * Rolle und Kundenbezug immer gemeinsam setzen - so passen sie zur Regel der Datenbank
     * (Mitarbeiterrollen ohne Kunde, KUNDE mit genau einem Kunden).
     */
    public void setRolleUndKunde(Rolle rolle, Kunde kunde) {
        this.rolle = rolle;
        this.kunde = rolle.brauchtKunde() ? kunde : null;
    }

    public Kunde getKunde() {
        return kunde;
    }

    /** Die ID liefert Hibernate auch bei nicht geladenem Kunden, ohne ihn nachzuladen. */
    public Long getKundeId() {
        return kunde == null ? null : kunde.getId();
    }

    public boolean isAktiv() {
        return aktiv;
    }

    public void setAktiv(boolean aktiv) {
        this.aktiv = aktiv;
    }

    public int getFehlversuche() {
        return fehlversuche;
    }

    public void setFehlversuche(int fehlversuche) {
        this.fehlversuche = fehlversuche;
    }

    public LocalDateTime getGesperrtBis() {
        return gesperrtBis;
    }

    public void setGesperrtBis(LocalDateTime gesperrtBis) {
        this.gesperrtBis = gesperrtBis;
    }

    public LocalDateTime getPasswortGeaendertAm() {
        return passwortGeaendertAm;
    }

    public LocalDateTime getLetzteAnmeldung() {
        return letzteAnmeldung;
    }

    public void setLetzteAnmeldung(LocalDateTime letzteAnmeldung) {
        this.letzteAnmeldung = letzteAnmeldung;
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }

    /** Bewusst ohne Passwort-Hash - so kann er auch nicht versehentlich im Log oder Audit-Trail landen. */
    @Override
    public String toString() {
        return "Benutzer[id=" + id + ", benutzername=" + benutzername + ", rolle=" + rolle + ", kundeId=" + getKundeId()
                + ", aktiv=" + aktiv + "]";
    }
}
