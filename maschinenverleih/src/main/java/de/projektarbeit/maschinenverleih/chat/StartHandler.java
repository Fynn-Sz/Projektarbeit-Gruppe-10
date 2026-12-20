package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.repository.ChatHinweisRepository;

/**
 * Begruessung, aktuelle Hinweise und Startvorschlaege je Rolle - auch die Antwort auf Dank, Gruss, Abschied und
 * auf Fragen, die der Assistent nicht versteht (Parameter {@value #ANLASS}).
 * <p>
 * Befristete Hinweise (z. B. "Wegen Inventur keine Abholung am 2. Januar") pflegen Administrator und
 * Sachbearbeitung auf der Seite /assistent; sie erscheinen beim Oeffnen des Chats fuer alle Angemeldeten.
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
    private final ChatHinweisRepository hinweise;

    public StartHandler(FaqKatalog katalog, ChatHinweisRepository hinweise) {
        this.katalog = katalog;
        this.hinweise = hinweise;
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
        var bausteine = new ArrayList<Baustein>();
        switch (anlass == null ? "" : anlass) {
            case GRUSS -> bausteine.add(text("Hallo! Wobei kann ich Ihnen helfen?"));
            case DANK -> bausteine.add(text("Gern geschehen! Kann ich sonst noch etwas für Sie tun?"));
            case ABSCHIED -> bausteine.add(text("Auf Wiedersehen! Sie können den Hilfe-Assistenten jederzeit wieder öffnen."));
            case UNKLAR -> {
                bausteine.add(new Baustein.Text(List.of("Das habe ich leider nicht verstanden. Versuchen Sie es mit "
                        + "anderen Worten, zum Beispiel " + beispiel(benutzer) + ", oder wählen Sie ein Thema.",
                        "Bei Fragen zu einer bestimmten Reservierung hilft Ihnen unsere Sachbearbeitung weiter.")));
                var verweise = new ArrayList<Baustein.Verweis>();
                if (benutzer.darf(TICKETS_EIGENE)) {
                    verweise.add(new Baustein.Verweis("Anliegen an die Sachbearbeitung senden",
                            "/tickets/neu?kanal=ASSISTENT"));
                }
                verweise.add(new Baustein.Verweis("Kontakt (Impressum)", "/impressum"));
                bausteine.add(new Baustein.Links(verweise));
            }
            default -> {
                bausteine.add(text(begruessung(benutzer)));
                // Beim Oeffnen und bei "Hilfe": was gerade wichtig ist
                hinweise.gueltigAm(kontext.heute()).forEach(h -> bausteine.add(new Baustein.Hinweis(h.getText())));
            }
        }
        return new ChatAntwort(bausteine, startVorschlaege(benutzer));
    }

    private static String begruessung(ChatBenutzer benutzer) {
        if (benutzer.siehtAlleReservierungen()) {
            return "Hallo! Ich bin der automatische Hilfe-Assistent. Ich zeige offene Anfragen und Auswertungen, "
                    + "beantworte Fragen zu Maschinen und Reservierungen und erkläre die Bedienung. Wählen Sie ein Thema "
                    + "oder schreiben Sie Ihre Frage.";
        }
        if (benutzer.darfReservieren()) {
            return "Hallo! Ich bin der automatische Hilfe-Assistent. Ich finde freie Maschinen für Ihren Zeitraum, "
                    + "nenne Preise, zeige den Stand Ihrer Reservierungen und beantworte häufige Fragen. Wählen Sie ein "
                    + "Thema oder schreiben Sie Ihre Frage.";
        }
        return "Hallo! Ich bin der automatische Hilfe-Assistent und beantworte häufige Fragen zur Bedienung. "
                + "Wählen Sie ein Thema oder schreiben Sie Ihre Frage.";
    }

    private static String beispiel(ChatBenutzer benutzer) {
        if (benutzer.istKunde()) {
            return "„Ich suche einen Bagger für nächste Woche“, „Ist meine Anfrage bestätigt?“ oder "
                    + "„Wie ändere ich mein Passwort?“";
        }
        if (benutzer.siehtAlleReservierungen()) {
            return "„Wie viele offene Anfragen gibt es?“, „Buchungen 2026 pro Monat“ oder „Wie ändere ich mein "
                    + "Passwort?“";
        }
        return benutzer.darfReservieren() ? "„Ich suche einen Bagger“ oder „Wie ändere ich mein Passwort?“"
                : "„Wie ändere ich mein Passwort?“";
    }

    /**
     * Die wichtigsten Funktionen der Rolle, die wichtigsten Fragen und "Alle Themen". Was der Benutzer nicht darf,
     * filtert der ChatService ohnehin heraus - die Auswahl hier ordnet nur.
     */
    public List<Vorschlag> startVorschlaege(ChatBenutzer benutzer) {
        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        if (benutzer.istKunde()) {
            vorschlaege.add(new Vorschlag("Meine Reservierungen", ChatAktion.RESERVIERUNGEN));
        }
        if (benutzer.darf(TICKETS_EIGENE)) {
            vorschlaege.add(new Vorschlag("Anliegen melden", ChatAktion.TICKET_MELDEN));
        }
        if (benutzer.darf(RESERVIERUNGEN_FREIGEBEN)) {
            vorschlaege.add(new Vorschlag("Offene Anfragen", ChatAktion.OFFENE_ANFRAGEN));
        }
        if (benutzer.darf(TICKETS_ALLE_LESEN)) {
            vorschlaege.add(new Vorschlag("Offene Tickets", ChatAktion.TICKETS));
        }
        if (benutzer.darf(RESERVIERUNGEN_ALLE_LESEN)) {
            vorschlaege.add(new Vorschlag("Auswertung", ChatAktion.AUSWERTUNG));
        }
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
