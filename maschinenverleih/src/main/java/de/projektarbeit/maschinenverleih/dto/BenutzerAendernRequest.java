package de.projektarbeit.maschinenverleih.dto;

import de.projektarbeit.maschinenverleih.model.Rolle;
import jakarta.validation.constraints.NotNull;

/**
 * Aenderung an einem Benutzerkonto. Der Benutzername bleibt unveraenderlich (er steht als Text im
 * Audit-Trail - eine Umbenennung wuerde die Nachvollziehbarkeit brechen).
 * {@link #toString()} ist ueberschrieben, damit ein neues Passwort nie in einem Log landet.
 *
 * @param neuesPasswort leer = bisheriges Passwort behalten
 * @param sperreAufheben Fehlversuche zuruecksetzen und eine Kontosperre sofort aufheben
 */
public record BenutzerAendernRequest(
        @NotNull(message = "Rolle ist ein Pflichtfeld")
        Rolle rolle,

        Long kundeId,

        String neuesPasswort,

        String neuesPasswortWiederholung,

        boolean sperreAufheben) {

    @Override
    public String toString() {
        return "BenutzerAendernRequest[rolle=" + rolle + ", kundeId=" + kundeId + ", neuesPasswort="
                + (neuesPasswort == null || neuesPasswort.isEmpty() ? "leer" : "geschuetzt")
                + ", sperreAufheben=" + sperreAufheben + "]";
    }
}
