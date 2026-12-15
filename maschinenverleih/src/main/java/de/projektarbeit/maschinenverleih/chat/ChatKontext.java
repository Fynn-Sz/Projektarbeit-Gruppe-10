package de.projektarbeit.maschinenverleih.chat;

import java.time.LocalDate;
import java.util.Map;

/**
 * Alles, was ein {@link ChatHandler} fuer seine Antwort braucht.
 *
 * @param parameter Auswahl aus Schaltflaechen oder aus dem Freitext erkannt (ungeprueft!)
 * @param heute     heutiges Datum (in Tests frei waehlbar)
 */
public record ChatKontext(ChatBenutzer benutzer, Map<String, String> parameter, LocalDate heute) {

    public ChatKontext {
        parameter = Map.copyOf(parameter);
    }

    /** Wert eines Parameters ohne fuehrende/folgende Leerzeichen, oder {@code null}. */
    public String parameter(String name) {
        String wert = parameter.get(name);
        return wert == null || wert.isBlank() ? null : wert.strip();
    }
}
