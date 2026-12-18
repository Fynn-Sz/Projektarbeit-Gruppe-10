package de.projektarbeit.maschinenverleih.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Eingaben fuer einen eigenen Begriff des Hilfe-Assistenten.
 *
 * @param bedeutung "kategorie-{id}", "standort-{id}" oder "wort" (dann gilt {@code ersatz})
 * @param ersatz    nur bei "wort": das Wort, das der Assistent stattdessen versteht
 */
public record ChatSynonymRequest(
        @NotBlank(message = "Begriff ist ein Pflichtfeld")
        @Size(max = 50, message = "Begriff darf höchstens 50 Zeichen lang sein")
        String begriff,

        @NotBlank(message = "Bedeutung: Bitte wählen Sie aus, was der Begriff bedeutet")
        String bedeutung,

        @Size(max = 50, message = "Ersatzwort darf höchstens 50 Zeichen lang sein")
        String ersatz) {
}
