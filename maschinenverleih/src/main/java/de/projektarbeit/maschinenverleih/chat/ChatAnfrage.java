package de.projektarbeit.maschinenverleih.chat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.constraints.Size;

/**
 * Eine Nachricht an den Hilfe-Assistenten - entweder Freitext oder eine Aktion aus einer Schaltflaeche.
 * Alle Angaben kommen vom Browser und sind deshalb nicht vertrauenswuerdig: Laenge und Anzahl sind begrenzt,
 * die Werte prueft der jeweilige Handler.
 *
 * @param text      Freitext aus dem Eingabefeld (max. {@value #MAX_TEXT} Zeichen); wird nicht gespeichert
 * @param aktion    Aktion einer Schaltflaeche; hat Vorrang vor dem Text
 * @param parameter bisherige Auswahl, z. B. {"kategorie": "3", "von": "2026-12-18"}
 */
public record ChatAnfrage(
        @Size(max = MAX_TEXT, message = "Die Nachricht darf höchstens " + MAX_TEXT + " Zeichen lang sein.") String text,
        ChatAktion aktion,
        @Size(max = 8) Map<@Size(max = 20) String, @Size(max = 40) String> parameter) {

    public static final int MAX_TEXT = 300;

    public ChatAnfrage {
        // Leere Angaben ({"von": null}) zaehlen wie fehlende
        var bereinigt = new LinkedHashMap<String, String>();
        if (parameter != null) {
            parameter.forEach((name, wert) -> {
                if (name != null && wert != null) {
                    bereinigt.put(name, wert);
                }
            });
        }
        parameter = Collections.unmodifiableMap(bereinigt);
    }
}
