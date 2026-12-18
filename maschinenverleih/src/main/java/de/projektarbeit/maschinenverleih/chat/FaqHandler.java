package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Antwort auf eine haeufige Frage (Parameter {@value #THEMA} = ID des Eintrags). Eintraege fuer bestimmte
 * Rollen bekommt nur, wem sie angeboten werden - geprueft in {@link #erlaubtFuer}, also auch bei Anfragen, die
 * nicht aus einer angebotenen Schaltflaeche stammen. Platzhalter wie {anzahl_maschinen} werden beim Antworten
 * mit den aktuellen Werten aus der Datenbank gefuellt ({@link Platzhalter}).
 */
@Component
public class FaqHandler implements ChatHandler {

    static final String THEMA = "thema";

    private final FaqKatalog katalog;
    private final Platzhalter platzhalter;

    public FaqHandler(FaqKatalog katalog, Platzhalter platzhalter) {
        this.katalog = katalog;
        this.platzhalter = platzhalter;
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
        return new ChatAntwort(eintrag.get().alsBausteine(platzhalter.fuer(kontext.heute())::apply), vorschlaege);
    }

    /** Schaltflaeche, die diese Frage stellt. */
    static Vorschlag vorschlag(FaqEintrag eintrag) {
        return new Vorschlag(eintrag.frage(), ChatAktion.FAQ, Map.of(THEMA, eintrag.id()));
    }
}
