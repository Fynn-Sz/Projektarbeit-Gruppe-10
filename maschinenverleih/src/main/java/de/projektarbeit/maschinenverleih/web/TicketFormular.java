package de.projektarbeit.maschinenverleih.web;

import de.projektarbeit.maschinenverleih.dto.TicketRequest;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketTyp;

/**
 * Formularobjekt zum Melden eines Anliegens bzw. Anlegen eines Tickets (US 17).
 * Die beiden Dringlichkeitsfragen fuer Kunden sind mit "Nein" ({@code false}) vorbelegt.
 */
public class TicketFormular {

    private TicketTyp typ;
    private Long kundeId;
    private Long reservierungId;
    private Long maschineId;
    private String betreff;
    private String beschreibung;
    private boolean maschineSteht;
    private boolean gefahr;
    private TicketPrioritaet prioritaet;
    private String kanal;

    public TicketRequest alsRequest() {
        return new TicketRequest(typ, kundeId, reservierungId, maschineId, betreff, beschreibung,
                maschineSteht, gefahr, prioritaet);
    }

    public TicketTyp getTyp() {
        return typ;
    }

    public void setTyp(TicketTyp typ) {
        this.typ = typ;
    }

    public Long getKundeId() {
        return kundeId;
    }

    public void setKundeId(Long kundeId) {
        this.kundeId = kundeId;
    }

    public Long getReservierungId() {
        return reservierungId;
    }

    public void setReservierungId(Long reservierungId) {
        this.reservierungId = reservierungId;
    }

    public Long getMaschineId() {
        return maschineId;
    }

    public void setMaschineId(Long maschineId) {
        this.maschineId = maschineId;
    }

    public String getBetreff() {
        return betreff;
    }

    public void setBetreff(String betreff) {
        this.betreff = betreff;
    }

    public String getBeschreibung() {
        return beschreibung;
    }

    public void setBeschreibung(String beschreibung) {
        this.beschreibung = beschreibung;
    }

    public boolean isMaschineSteht() {
        return maschineSteht;
    }

    public void setMaschineSteht(boolean maschineSteht) {
        this.maschineSteht = maschineSteht;
    }

    public boolean isGefahr() {
        return gefahr;
    }

    public void setGefahr(boolean gefahr) {
        this.gefahr = gefahr;
    }

    public TicketPrioritaet getPrioritaet() {
        return prioritaet;
    }

    public void setPrioritaet(TicketPrioritaet prioritaet) {
        this.prioritaet = prioritaet;
    }

    public String getKanal() {
        return kanal;
    }

    public void setKanal(String kanal) {
        this.kanal = kanal;
    }
}
