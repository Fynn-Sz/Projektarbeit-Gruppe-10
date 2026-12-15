package de.projektarbeit.maschinenverleih.chat;

import java.util.Map;
import java.util.Set;

import de.projektarbeit.maschinenverleih.model.Berechtigung;

/**
 * Beantwortet genau eine {@link ChatAktion} (Strategie-Muster). Neue Faehigkeiten des Assistenten sind neue
 * Handler - der {@link ChatService} findet sie automatisch.
 * <p>
 * Die Rechte prueft der ChatService VOR dem Aufruf ({@link #berechtigungen()} und {@link #erlaubtFuer}) und
 * filtert damit auch die Vorschlaege. Ein Handler muss sie in {@link #beantworte} nicht noch einmal pruefen.
 */
public interface ChatHandler {

    ChatAktion aktion();

    /** Kurzer Name fuer Meldungen, z. B. "Maschinensuche". */
    String bezeichnung();

    /** Mindestens eine dieser Berechtigungen ist noetig. Leer: jeder angemeldete Benutzer. */
    default Set<Berechtigung> berechtigungen() {
        return Set.of();
    }

    /** Feinere Pruefung fuer einzelne Inhalte, z. B. FAQ-Eintraege nur fuer Mitarbeiter. */
    default boolean erlaubtFuer(ChatBenutzer benutzer, Map<String, String> parameter) {
        return true;
    }

    ChatAntwort beantworte(ChatKontext kontext);
}
