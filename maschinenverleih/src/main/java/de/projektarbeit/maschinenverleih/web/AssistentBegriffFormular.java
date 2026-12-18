package de.projektarbeit.maschinenverleih.web;

import de.projektarbeit.maschinenverleih.dto.ChatSynonymRequest;

/** Formular "Eigenen Begriff anlegen" (Seite /assistent). */
public class AssistentBegriffFormular {

    private String begriff;
    private String bedeutung;
    private String ersatz;

    public ChatSynonymRequest alsRequest() {
        return new ChatSynonymRequest(begriff, bedeutung, "wort".equals(bedeutung) ? ersatz : null);
    }

    public String getBegriff() { return begriff; }
    public void setBegriff(String begriff) { this.begriff = begriff; }
    public String getBedeutung() { return bedeutung; }
    public void setBedeutung(String bedeutung) { this.bedeutung = bedeutung; }
    public String getErsatz() { return ersatz; }
    public void setErsatz(String ersatz) { this.ersatz = ersatz; }
}
