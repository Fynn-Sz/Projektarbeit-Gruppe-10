package de.projektarbeit.maschinenverleih.web;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

import de.projektarbeit.maschinenverleih.dto.ChatFaqRequest;
import de.projektarbeit.maschinenverleih.model.ChatFaq;
import de.projektarbeit.maschinenverleih.model.Rolle;

/** Formular "Häufige Frage anlegen/bearbeiten" (Seite /assistent). Pruefregeln: ChatFaqRequest, AssistentPflegeService. */
public class AssistentFrageFormular {

    private String frage;
    private String antwort;
    private String schritte;
    private String links;
    private String stichwoerter;
    private Set<Rolle> zielgruppen = new LinkedHashSet<>();
    private Integer reihenfolge = 100;
    private boolean aufStart;
    private boolean sucheAnbieten;
    private boolean aktiv = true;

    public static AssistentFrageFormular von(ChatFaq f) {
        var formular = new AssistentFrageFormular();
        formular.frage = f.getFrage();
        formular.antwort = f.getAntwort();
        formular.schritte = f.getSchritte();
        formular.links = f.getLinks();
        formular.stichwoerter = f.getStichwoerter();
        formular.zielgruppen = f.getZielgruppen().isEmpty() ? new LinkedHashSet<>() : EnumSet.copyOf(f.getZielgruppen());
        formular.reihenfolge = f.getReihenfolge();
        formular.aufStart = f.isAufStart();
        formular.sucheAnbieten = f.isSucheAnbieten();
        formular.aktiv = f.isAktiv();
        return formular;
    }

    public ChatFaqRequest alsRequest() {
        return new ChatFaqRequest(frage, antwort, schritte, links, stichwoerter,
                zielgruppen == null ? Set.of() : Set.copyOf(zielgruppen), reihenfolge, aufStart, sucheAnbieten, aktiv);
    }

    public String getFrage() { return frage; }
    public void setFrage(String frage) { this.frage = frage; }
    public String getAntwort() { return antwort; }
    public void setAntwort(String antwort) { this.antwort = antwort; }
    public String getSchritte() { return schritte; }
    public void setSchritte(String schritte) { this.schritte = schritte; }
    public String getLinks() { return links; }
    public void setLinks(String links) { this.links = links; }
    public String getStichwoerter() { return stichwoerter; }
    public void setStichwoerter(String stichwoerter) { this.stichwoerter = stichwoerter; }
    public Set<Rolle> getZielgruppen() { return zielgruppen; }
    public void setZielgruppen(Set<Rolle> zielgruppen) { this.zielgruppen = zielgruppen; }
    public Integer getReihenfolge() { return reihenfolge; }
    public void setReihenfolge(Integer reihenfolge) { this.reihenfolge = reihenfolge; }
    public boolean isAufStart() { return aufStart; }
    public void setAufStart(boolean aufStart) { this.aufStart = aufStart; }
    public boolean isSucheAnbieten() { return sucheAnbieten; }
    public void setSucheAnbieten(boolean sucheAnbieten) { this.sucheAnbieten = sucheAnbieten; }
    public boolean isAktiv() { return aktiv; }
    public void setAktiv(boolean aktiv) { this.aktiv = aktiv; }
}
