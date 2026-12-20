package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** Liste aller haeufigen Fragen, die der Benutzer sehen darf - und Beispiele, was er sonst fragen kann. */
@Component
public class ThemenHandler implements ChatHandler {

    private final FaqKatalog katalog;

    public ThemenHandler(FaqKatalog katalog) {
        this.katalog = katalog;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.THEMEN;
    }

    @Override
    public String bezeichnung() {
        return "Themen";
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        var bausteine = new ArrayList<Baustein>();
        bausteine.add(new Baustein.Text(List.of(
                "Zu diesen Themen kann ich Ihnen helfen. Wählen Sie eines aus oder schreiben Sie Ihre Frage – zum Beispiel:")));
        bausteine.add(new Baustein.Liste(beispiele(benutzer), false));

        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        katalog.sichtbarFuer(benutzer).stream().map(FaqHandler::vorschlag).forEach(vorschlaege::add);
        return new ChatAntwort(bausteine, vorschlaege);
    }

    /** Beispielsaetze passend zu den Rechten - nur, was der Benutzer auch fragen darf. */
    private static List<String> beispiele(ChatBenutzer benutzer) {
        var beispiele = new ArrayList<String>();
        if (benutzer.darfReservieren()) {
            beispiele.add("„Ich suche einen Bagger in Bielefeld für nächste Woche“");
        }
        beispiele.add("„Was kostet der Minibagger für 4 Tage?“");
        beispiele.add("„Welches Baujahr hat die Rüttelplatte?“");
        if (benutzer.istKunde()) {
            beispiele.add("„Ist meine Anfrage bestätigt?“");
        }
        if (benutzer.darf(TICKETS_EIGENE)) {
            beispiele.add("„Stand meines Anliegens“ oder „Der Minibagger funktioniert nicht“");
        }
        if (benutzer.siehtAlleReservierungen()) {
            beispiele.add("„Wie viele offene Anfragen gibt es?“");
            if (benutzer.darf(TICKETS_ALLE_LESEN)) {
                beispiele.add("„Wie viele offene Tickets gibt es?“");
            }
            beispiele.add("„Ist Reservierung #12 bestätigt?“");
            beispiele.add(benutzer.darf(ABRECHNUNG_EXPORTIEREN)
                    ? "„Umsatz 2026 pro Monat“"
                    : "„Buchungen 2026 pro Monat“");
        }
        return beispiele;
    }
}
