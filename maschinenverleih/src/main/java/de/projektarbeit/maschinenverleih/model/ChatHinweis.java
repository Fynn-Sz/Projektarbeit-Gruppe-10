package de.projektarbeit.maschinenverleih.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Zeitlich begrenzter Hinweis, den der Hilfe-Assistent beim Oeffnen zeigt (Tabelle chat_hinweis,
 * Migration 006), z. B. "Wegen Inventur sind vom 2. bis 4. Januar keine Abholungen moeglich."
 * Gilt von {@code gueltigVon} bis einschliesslich {@code gueltigBis} fuer alle angemeldeten Benutzer.
 */
@Entity
@Table(name = "chat_hinweis")
public class ChatHinweis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String text;
    private LocalDate gueltigVon;
    private LocalDate gueltigBis;

    @Column(updatable = false)
    private LocalDateTime erstelltAm;

    private LocalDateTime geaendertAm;

    public ChatHinweis() {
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

    /** Gilt der Hinweis an diesem Tag? */
    public boolean giltAm(LocalDate tag) {
        return !tag.isBefore(gueltigVon) && !tag.isAfter(gueltigBis);
    }

    public Long getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public LocalDate getGueltigVon() {
        return gueltigVon;
    }

    public void setGueltigVon(LocalDate gueltigVon) {
        this.gueltigVon = gueltigVon;
    }

    public LocalDate getGueltigBis() {
        return gueltigBis;
    }

    public void setGueltigBis(LocalDate gueltigBis) {
        this.gueltigBis = gueltigBis;
    }

    public LocalDateTime getErstelltAm() {
        return erstelltAm;
    }

    public LocalDateTime getGeaendertAm() {
        return geaendertAm;
    }
}
