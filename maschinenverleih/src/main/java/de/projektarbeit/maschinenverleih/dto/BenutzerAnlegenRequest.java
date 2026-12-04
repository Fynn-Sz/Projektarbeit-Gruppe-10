package de.projektarbeit.maschinenverleih.dto;

import de.projektarbeit.maschinenverleih.model.Rolle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Neues Benutzerkonto. Regeln, die mehrere Felder betreffen (Kunde bei Rolle KUNDE, Passwortlaenge,
 * Wiederholung, Eindeutigkeit), prueft der BenutzerVerwaltungService.
 * {@link #toString()} ist ueberschrieben, damit das Startpasswort nie in einem Log landet.
 */
public record BenutzerAnlegenRequest(
        // Leeres Feld meldet nur "Pflichtfeld" (die Laengenregel laesst den leeren Text bewusst durch)
        @NotBlank(message = "Benutzername ist ein Pflichtfeld")
        @Pattern(regexp = "|.{3,50}", message = "Benutzername muss 3 bis 50 Zeichen lang sein")
        @Pattern(regexp = "[\\p{L}\\p{N}._@-]*",
                message = "Benutzername darf nur Buchstaben, Ziffern und die Zeichen . _ @ - enthalten (keine Leerzeichen)")
        String benutzername,

        @NotNull(message = "Rolle ist ein Pflichtfeld")
        Rolle rolle,

        // Nur bei Rolle KUNDE: ID des verknuepften Kunden
        Long kundeId,

        @NotBlank(message = "Passwort ist ein Pflichtfeld")
        String passwort,

        String passwortWiederholung) {

    @Override
    public String toString() {
        return "BenutzerAnlegenRequest[benutzername=" + benutzername + ", rolle=" + rolle + ", kundeId=" + kundeId
                + ", passwort=geschuetzt]";
    }
}
