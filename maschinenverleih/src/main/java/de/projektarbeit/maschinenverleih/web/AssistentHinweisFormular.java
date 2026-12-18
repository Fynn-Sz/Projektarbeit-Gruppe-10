package de.projektarbeit.maschinenverleih.web;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import de.projektarbeit.maschinenverleih.dto.ChatHinweisRequest;
import de.projektarbeit.maschinenverleih.model.ChatHinweis;

/** Formular "Hinweis anlegen/bearbeiten" (Seite /assistent). */
public class AssistentHinweisFormular {

    private String text;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate gueltigVon;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate gueltigBis;

    /** Neuer Hinweis: ab heute fuer eine Woche. */
    public static AssistentHinweisFormular neu(LocalDate heute) {
        var formular = new AssistentHinweisFormular();
        formular.gueltigVon = heute;
        formular.gueltigBis = heute.plusDays(6);
        return formular;
    }

    public static AssistentHinweisFormular von(ChatHinweis h) {
        var formular = new AssistentHinweisFormular();
        formular.text = h.getText();
        formular.gueltigVon = h.getGueltigVon();
        formular.gueltigBis = h.getGueltigBis();
        return formular;
    }

    public ChatHinweisRequest alsRequest() {
        return new ChatHinweisRequest(text, gueltigVon, gueltigBis);
    }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public LocalDate getGueltigVon() { return gueltigVon; }
    public void setGueltigVon(LocalDate gueltigVon) { this.gueltigVon = gueltigVon; }
    public LocalDate getGueltigBis() { return gueltigBis; }
    public void setGueltigBis(LocalDate gueltigBis) { this.gueltigBis = gueltigBis; }
}
