package de.projektarbeit.maschinenverleih.chat;

import java.util.Map;

/**
 * Antwortvorschlag als Schaltflaeche. Ein Klick schickt {@code aktion} und {@code parameter} zurueck -
 * so traegt jeder Schritt die bisherige Auswahl mit, und der Server muss sich nichts merken.
 *
 * @param text Beschriftung der Schaltflaeche (erscheint im Verlauf auch als Nachricht des Benutzers)
 */
public record Vorschlag(String text, ChatAktion aktion, Map<String, String> parameter) {

    public Vorschlag {
        parameter = Map.copyOf(parameter);
    }

    public Vorschlag(String text, ChatAktion aktion) {
        this(text, aktion, Map.of());
    }
}
