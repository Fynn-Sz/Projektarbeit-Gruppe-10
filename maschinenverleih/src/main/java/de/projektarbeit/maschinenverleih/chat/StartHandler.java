package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Begruessung und Startvorschlaege je Rolle - auch die Antwort auf Dank, Gruss, Abschied und auf Fragen, die der
 * Assistent nicht versteht (Parameter {@value #ANLASS}).
 */
@Component
public class StartHandler implements ChatHandler {

    static final String ANLASS = "anlass";
    static final String HILFE = "hilfe";
    static final String GRUSS = "gruss";
    static final String DANK = "dank";
    static final String ABSCHIED = "abschied";
    static final String UNKLAR = "unklar";

    /** So viele FAQ-Eintraege erscheinen beim Start als Vorschlag. */
    static final int FAQ_AUF_START = 3;

    private final FaqKatalog katalog;

    public StartHandler(FaqKatalog katalog) {
        this.katalog = katalog;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.START;
    }

    @Override
    public String bezeichnung() {
        return "Start";
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        String anlass = kontext.parameter(ANLASS);
        List<Baustein> bausteine = switch (anlass == null ? "" : anlass) {
            case GRUSS -> List.of(text("Hallo! Wobei kann ich Ihnen helfen?"));
            case DANK -> List.of(text("Gern geschehen! Kann ich sonst noch etwas für Sie tun?"));
            case ABSCHIED -> List.of(text("Auf Wiedersehen! Sie können den Hilfe-Assistenten jederzeit wieder öffnen."));
            case UNKLAR -> List.of(
                    new Baustein.Text(List.of("Das habe ich leider nicht verstanden. Versuchen Sie es mit anderen "
                            + "Worten, zum Beispiel " + (benutzer.darfReservieren() ? "„Ich suche einen Bagger“ oder " : "")
                            + "„Wie ändere ich mein Passwort?“, oder wählen Sie ein Thema.",
                            "Bei Fragen zu einer bestimmten Reservierung hilft Ihnen unsere Sachbearbeitung weiter.")),
                    new Baustein.Links(List.of(new Baustein.Verweis("Kontakt (Impressum)", "/impressum"))));
            default -> List.of(text(benutzer.darfReservieren()
                    ? "Hallo! Ich bin der automatische Hilfe-Assistent. Ich finde freie Maschinen für Ihren Zeitraum "
                            + "und beantworte häufige Fragen. Wählen Sie ein Thema oder schreiben Sie Ihre Frage."
                    : "Hallo! Ich bin der automatische Hilfe-Assistent und beantworte häufige Fragen zur Bedienung. "
                            + "Wählen Sie ein Thema oder schreiben Sie Ihre Frage."));
        };
        return new ChatAntwort(bausteine, startVorschlaege(benutzer));
    }

    /** "Maschine suchen", die wichtigsten Fragen der Rolle und "Alle Themen". */
    public List<Vorschlag> startVorschlaege(ChatBenutzer benutzer) {
        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        katalog.sichtbarFuer(benutzer).stream()
                .filter(FaqEintrag::aufStart)
                .limit(FAQ_AUF_START)
                .map(FaqHandler::vorschlag)
                .forEach(vorschlaege::add);
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return vorschlaege;
    }

    private static Baustein text(String absatz) {
        return new Baustein.Text(List.of(absatz));
    }
}
