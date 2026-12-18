package de.projektarbeit.maschinenverleih.model;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Haeufige Frage des Hilfe-Assistenten (Tabelle chat_faq, Migration 006) - von Administrator und
 * Sachbearbeitung auf der Seite /assistent gepflegt.
 * <p>
 * Die Texte sind reiner Text: Der Browser setzt sie nie als HTML ein. Absaetze der Antwort trennt eine
 * Leerzeile, Schritte und Links stehen je in einer eigenen Zeile (Links als "Text | /adresse").
 * <p>
 * Die Zielgruppe (Rollen) entscheidet nur, wem die Frage angeboten wird - eine Zugriffsregel ist sie nicht:
 * Was ein Benutzer tun darf, pruefen weiterhin SecurityConfig und ZugriffsPruefung.
 */
@Entity
@Table(name = "chat_faq")
public class ChatFaq {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String frage;
    private String antwort;
    private String schritte;
    private String links;
    private String stichwoerter;
    private int reihenfolge = 100;
    private boolean aufStart;
    private boolean sucheAnbieten;
    private boolean aktiv = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "chat_faq_zielgruppe", joinColumns = @JoinColumn(name = "faq_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "rolle")
    private Set<Rolle> zielgruppen = EnumSet.noneOf(Rolle.class);

    @Column(updatable = false)
    private LocalDateTime erstelltAm;

    private LocalDateTime geaendertAm;

    public ChatFaq() {
    }

    @PrePersist
    void vorDemAnlegen() {
        erstelltAm = LocalDateTime.now();
        geaendertAm = erstelltAm;
    }

    @PreUpdate
    void vorDemAendern() {
        geaendertAm = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getFrage() {
        return frage;
    }

    public void setFrage(String frage) {
        this.frage = frage;
    }

    public String getAntwort() {
        return antwort;
    }

    public void setAntwort(String antwort) {
        this.antwort = antwort;
    }

    public String getSchritte() {
        return schritte;
    }

    public void setSchritte(String schritte) {
        this.schritte = schritte;
    }

    public String getLinks() {
        return links;
    }

    public void setLinks(String links) {
        this.links = links;
    }

    public String getStichwoerter() {
        return stichwoerter;
    }

    public void setStichwoerter(String stichwoerter) {
        this.stichwoerter = stichwoerter;
    }

    public int getReihenfolge() {
        return reihenfolge;
    }

    public void setReihenfolge(int reihenfolge) {
        this.reihenfolge = reihenfolge;
    }

    public boolean isAufStart() {
        return aufStart;
    }

    public void setAufStart(boolean aufStart) {
        this.aufStart = aufStart;
    }

    public boolean isSucheAnbieten() {
        return sucheAnbieten;
    }

    public void setSucheAnbieten(boolean sucheAnbieten) {
        this.sucheAnbieten = sucheAnbieten;
    }

    public boolean isAktiv() {
        return aktiv;
    }

    public void setAktiv(boolean aktiv) {
        this.aktiv = aktiv;
    }

    public Set<Rolle> getZielgruppen() {
        return zielgruppen;
    }

    /** Ersetzt die Zielgruppen (dieselbe Sammlung bleibt erhalten - so erkennt JPA die Aenderung). */
    public void setZielgruppen(Set<Rolle> rollen) {
        zielgruppen.clear();
        zielgruppen.addAll(rollen);
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }

    public LocalDateTime getGeaendertAm() {
        return geaendertAm;
    }
}
