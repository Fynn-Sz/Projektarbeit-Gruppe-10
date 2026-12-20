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
 * Ein Anliegen eines Kunden oder ein interner Vorgang (Rueckgabe-Abweichung, Werkstattauftrag) zu US 17.
 * <p>
 * {@link #toString()} enthaelt bewusst keine Freitexte (Betreff, Beschreibung, Loesung), damit sie auch nicht
 * versehentlich in Logs oder im Audit-Log landen.
 */
@Entity
@Table(name = "ticket")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private TicketTyp typ;

    @Enumerated(EnumType.STRING)
    private TicketStatus status = TicketStatus.NEU;

    @Enumerated(EnumType.STRING)
    private TicketPrioritaet prioritaet = TicketPrioritaet.NORMAL;

    @Enumerated(EnumType.STRING)
    private TicketKanal kanal = TicketKanal.PORTAL;

    private String betreff;
    private String beschreibung;

    /** Gehoert zu genau einem Kunden - nur beim Werkstattauftrag {@code null}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kunde_id")
    private Kunde kunde;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservierung_id")
    private Reservierung reservierung;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "maschine_id")
    private Maschine maschine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "erstellt_von_id")
    private Benutzer erstelltVon;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zustaendig_id")
    private Benutzer zustaendig;

    private String loesung;
    private LocalDateTime erstelltAm;
    private LocalDateTime geaendertAm;
    private LocalDateTime geloestAm;
    private LocalDateTime geschlossenAm;

    protected Ticket() {
    }

    public Ticket(TicketTyp typ, TicketPrioritaet prioritaet, TicketKanal kanal, String betreff, String beschreibung,
            Kunde kunde, Reservierung reservierung, Maschine maschine, Benutzer erstelltVon) {
        this.typ = typ;
        this.status = TicketStatus.NEU;
        this.prioritaet = prioritaet;
        this.kanal = kanal;
        this.betreff = betreff;
        this.beschreibung = beschreibung;
        this.kunde = kunde;
        this.reservierung = reservierung;
        this.maschine = maschine;
        this.erstelltVon = erstelltVon;
    }

    @PrePersist
    void vorDemSpeichern() {
        LocalDateTime jetzt = LocalDateTime.now();
        if (erstelltAm == null) {
            erstelltAm = jetzt;
        }
        if (geaendertAm == null) {
            geaendertAm = erstelltAm;
        }
    }

    /** Mitarbeiter uebernimmt ein noch nicht zugewiesenes Ticket. */
    public void uebernehmen(Benutzer bearbeiter, LocalDateTime jetzt) {
        this.zustaendig = bearbeiter;
        if (this.status == TicketStatus.NEU) {
            this.status = TicketStatus.IN_BEARBEITUNG;
        }
        this.geaendertAm = jetzt;
    }

    /** Mitarbeiter weist das Ticket einem aktiven Bearbeiter zu. */
    public void zuweisen(Benutzer bearbeiter, LocalDateTime jetzt) {
        this.zustaendig = bearbeiter;
        if (this.status == TicketStatus.NEU) {
            this.status = TicketStatus.IN_BEARBEITUNG;
        }
        this.geaendertAm = jetzt;
    }

    public void prioritaetAendern(TicketPrioritaet neuePrioritaet, LocalDateTime jetzt) {
        this.prioritaet = neuePrioritaet;
        this.geaendertAm = jetzt;
    }

    /** Oeffentliche Antwort eines Mitarbeiters an den Kunden. */
    public void antwortVonMitarbeiter(Benutzer bearbeiter, boolean aufKundeWarten, LocalDateTime jetzt) {
        if (this.status == TicketStatus.NEU && this.zustaendig == null) {
            this.zustaendig = bearbeiter;
        }
        this.status = aufKundeWarten ? TicketStatus.WARTET_AUF_KUNDE : TicketStatus.IN_BEARBEITUNG;
        this.geaendertAm = jetzt;
    }

    /** Oeffentliche Nachricht des Kunden: beendet den Wartezustand auf Kundenseite. */
    public void nachrichtVonKunde(LocalDateTime jetzt) {
        if (this.status == TicketStatus.WARTET_AUF_KUNDE) {
            this.status = TicketStatus.IN_BEARBEITUNG;
        }
        this.geaendertAm = jetzt;
    }

    /** Interne Notiz aendert den Status nicht, aktualisiert aber die letzte Aktivitaet. */
    public void notizVermerken(LocalDateTime jetzt) {
        this.geaendertAm = jetzt;
    }

    /** Als geloest markieren - mit sichtbarem Loesungstext fuer den Kunden. */
    public void loesen(Benutzer bearbeiter, String loesungsText, LocalDateTime jetzt) {
        if (this.zustaendig == null) {
            this.zustaendig = bearbeiter;
        }
        this.status = TicketStatus.GELOEST;
        this.loesung = loesungsText;
        this.geloestAm = jetzt;
        this.geaendertAm = jetzt;
    }

    /** Geloestes Ticket wieder oeffnen (Kunde oder Mitarbeiter). */
    public void wiederOeffnen(LocalDateTime jetzt) {
        this.status = TicketStatus.IN_BEARBEITUNG;
        this.geloestAm = null;
        this.geaendertAm = jetzt;
    }

    /** Geloestes Ticket endgueltig schliessen (Loesungstext bleibt erhalten). */
    public void schliessenAusGeloest(LocalDateTime jetzt) {
        this.status = TicketStatus.GESCHLOSSEN;
        this.geschlossenAm = jetzt;
        this.geaendertAm = jetzt;
    }

    /** Offenes Ticket direkt ohne Loesung schliessen (z. B. Duplikat) - mit Pflicht-Abschlussgrund. */
    public void direktSchliessen(String abschlussgrund, LocalDateTime jetzt) {
        this.status = TicketStatus.GESCHLOSSEN;
        this.loesung = abschlussgrund;
        this.geschlossenAm = jetzt;
        this.geaendertAm = jetzt;
    }

    public Long getId() {
        return id;
    }

    public TicketTyp getTyp() {
        return typ;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public TicketPrioritaet getPrioritaet() {
        return prioritaet;
    }

    public TicketKanal getKanal() {
        return kanal;
    }

    public String getBetreff() {
        return betreff;
    }

    public String getBeschreibung() {
        return beschreibung;
    }

    public Kunde getKunde() {
        return kunde;
    }

    public Long getKundeId() {
        return kunde == null ? null : kunde.getId();
    }

    public Reservierung getReservierung() {
        return reservierung;
    }

    public Long getReservierungId() {
        return reservierung == null ? null : reservierung.getId();
    }

    public Maschine getMaschine() {
        return maschine;
    }

    public Long getMaschineId() {
        return maschine == null ? null : maschine.getId();
    }

    public Benutzer getErstelltVon() {
        return erstelltVon;
    }

    public Benutzer getZustaendig() {
        return zustaendig;
    }

    public String getLoesung() {
        return loesung;
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }

    public LocalDateTime getGeaendertAm() {
        return geaendertAm;
    }

    public LocalDateTime getGeloestAm() {
        return geloestAm;
    }

    public LocalDateTime getGeschlossenAm() {
        return geschlossenAm;
    }

    @Override
    public String toString() {
        return "Ticket[id=" + id + ", typ=" + typ + ", status=" + status + ", prioritaet=" + prioritaet + "]";
    }
}
