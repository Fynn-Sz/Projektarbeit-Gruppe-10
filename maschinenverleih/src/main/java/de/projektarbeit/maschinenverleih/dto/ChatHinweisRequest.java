package de.projektarbeit.maschinenverleih.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Eingaben fuer einen befristeten Hinweis im Hilfe-Assistenten (z. B. "Inventur am 2. Januar"). */
public record ChatHinweisRequest(
        @NotBlank(message = "Text ist ein Pflichtfeld")
        @Size(max = 300, message = "Text darf höchstens 300 Zeichen lang sein")
        String text,

        @NotNull(message = "Gültig von ist ein Pflichtfeld")
        LocalDate gueltigVon,

        @NotNull(message = "Gültig bis ist ein Pflichtfeld")
        LocalDate gueltigBis) {
}
