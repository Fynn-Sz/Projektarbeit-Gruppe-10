package de.projektarbeit.maschinenverleih.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Eigener Begriff fuer den Hilfe-Assistenten (Tabelle chat_synonym, Migration 006): "Hebebuehne" bedeutet die
 * Kategorie Arbeitsbuehne, "GT" den Standort Guetersloh, "Kohle" das Wort "Preis". Genau eines der drei Ziele
 * ist gesetzt - die Datenbank prueft das ebenfalls (ck_chat_synonym_ziel).
 * <p>
 * Der Begriff wird vereinheitlicht gespeichert (TextNormalisierer): Kleinbuchstaben, ae statt ä, ein Wort.
 */
@Entity
@Table(name = "chat_synonym")
public class ChatSynonym {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String begriff;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kategorie_id")
    private Kategorie kategorie;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "standort_id")
    private Standort standort;

    private String ersatz;

    @Column(updatable = false)
    private LocalDateTime erstelltAm;

    protected ChatSynonym() {
    }

    private ChatSynonym(String begriff, Kategorie kategorie, Standort standort, String ersatz) {
        this.begriff = begriff;
        this.kategorie = kategorie;
        this.standort = standort;
        this.ersatz = ersatz;
    }

    public static ChatSynonym fuerKategorie(String begriff, Kategorie kategorie) {
        return new ChatSynonym(begriff, kategorie, null, null);
    }

    public static ChatSynonym fuerStandort(String begriff, Standort standort) {
        return new ChatSynonym(begriff, null, standort, null);
    }

    public static ChatSynonym fuerWort(String begriff, String ersatz) {
        return new ChatSynonym(begriff, null, null, ersatz);
    }

    @PrePersist
    void vorDemAnlegen() {
        erstelltAm = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getBegriff() {
        return begriff;
    }

    public Kategorie getKategorie() {
        return kategorie;
    }

    public Standort getStandort() {
        return standort;
    }

    public String getErsatz() {
        return ersatz;
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }
}
