package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** Liste aller haeufigen Fragen, die der Benutzer sehen darf. */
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
        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        katalog.sichtbarFuer(kontext.benutzer()).stream().map(FaqHandler::vorschlag).forEach(vorschlaege::add);
        return new ChatAntwort(List.of(new Baustein.Text(List.of(
                "Zu diesen Themen kann ich Ihnen helfen. Wählen Sie eines aus oder schreiben Sie Ihre Frage."))),
                vorschlaege);
    }
}
