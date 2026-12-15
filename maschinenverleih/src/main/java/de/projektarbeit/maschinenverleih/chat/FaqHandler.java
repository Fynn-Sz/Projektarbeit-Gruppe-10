package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Antwort auf eine haeufige Frage (Parameter {@value #THEMA}). Eintraege fuer bestimmte Rollen (z. B. nur
 * Mitarbeiter) bekommt nur, wer sie sehen darf - geprueft in {@link #erlaubtFuer}, also auch bei Anfragen,
 * die nicht aus einer angebotenen Schaltflaeche stammen.
 */
@Component
public class FaqHandler implements ChatHandler {

    static final String THEMA = "thema";

    private final FaqKatalog katalog;

    public FaqHandler(FaqKatalog katalog) {
        this.katalog = katalog;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.FAQ;
    }

    @Override
    public String bezeichnung() {
        return "Häufige Fragen";
    }

    /** Unbekannte Themen sind erlaubt (die Antwort sagt dann, dass es dazu nichts gibt), fremde nicht. */
    @Override
    public boolean erlaubtFuer(ChatBenutzer benutzer, Map<String, String> parameter) {
        return katalog.finde(parameter.get(THEMA)).map(eintrag -> eintrag.sichtbarFuer(benutzer)).orElse(true);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        var eintrag = katalog.finde(kontext.parameter(THEMA));
        if (eintrag.isEmpty()) {
            return new ChatAntwort(List.of(new Baustein.Hinweis("Zu diesem Thema habe ich leider keine Antwort.")),
                    List.of(new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
        }
        var vorschlaege = new ArrayList<Vorschlag>();
        if (eintrag.get().sucheAnbieten()) {
            vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        }
        vorschlaege.add(new Vorschlag("Weitere Themen", ChatAktion.THEMEN));
        return new ChatAntwort(eintrag.get().alsBausteine(), vorschlaege);
    }

    /** Schaltflaeche, die diese Frage stellt. */
    static Vorschlag vorschlag(FaqEintrag eintrag) {
        return new Vorschlag(eintrag.frage(), ChatAktion.FAQ, Map.of(THEMA, eintrag.id()));
    }
}
