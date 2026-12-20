package de.projektarbeit.maschinenverleih.dto;

import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Eingabedaten zum Anlegen eines Tickets (US 17).
 * Die Reihenfolge der Felder entspricht der Reihenfolge im Webformular, damit {@code Formularpruefung}
 * die Fehlerliste von oben nach unten passend zu den Eingabefeldern sortiert.
 */
public record TicketRequest(
        @NotNull(message = "Art ist ein Pflichtfeld")
        TicketTyp typ,

        Long kundeId,

        Long reservierungId,

        Long maschineId,

        @NotBlank(message = "Betreff ist ein Pflichtfeld")
        @Size(max = 150, message = "Betreff darf höchstens 150 Zeichen lang sein")
        String betreff,

        @NotBlank(message = "Beschreibung ist ein Pflichtfeld")
        @Size(max = 2000, message = "Beschreibung darf höchstens 2000 Zeichen lang sein")
        String beschreibung,

        Boolean maschineSteht,

        Boolean gefahr,

        TicketPrioritaet prioritaet) {
}
