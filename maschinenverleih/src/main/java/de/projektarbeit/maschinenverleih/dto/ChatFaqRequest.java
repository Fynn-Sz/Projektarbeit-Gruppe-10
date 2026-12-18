package de.projektarbeit.maschinenverleih.dto;

import java.util.Set;

import de.projektarbeit.maschinenverleih.model.Rolle;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Eingaben fuer "Haeufige Frage anlegen/aendern" auf der Seite /assistent. Inhaltliche Regeln (Platzhalter,
 * Links, Stichwoerter, eindeutige Frage) prueft der AssistentPflegeService.
 *
 * @param antwort  Absaetze durch eine Leerzeile getrennt
 * @param schritte ein Schritt pro Zeile (optional)
 * @param links    ein Link pro Zeile, "Text | /adresse" (optional)
 */
public record ChatFaqRequest(
        @NotBlank(message = "Frage ist ein Pflichtfeld")
        @Size(max = 150, message = "Frage darf höchstens 150 Zeichen lang sein")
        String frage,

        @NotBlank(message = "Antwort ist ein Pflichtfeld")
        @Size(max = 2000, message = "Antwort darf höchstens 2000 Zeichen lang sein")
        String antwort,

        @Size(max = 2000, message = "Schritte dürfen zusammen höchstens 2000 Zeichen lang sein")
        String schritte,

        @Size(max = 1000, message = "Links dürfen zusammen höchstens 1000 Zeichen lang sein")
        String links,

        @NotBlank(message = "Stichwörter sind ein Pflichtfeld – ohne sie findet der Assistent die Antwort nicht")
        @Size(max = 500, message = "Stichwörter dürfen zusammen höchstens 500 Zeichen lang sein")
        String stichwoerter,

        @NotEmpty(message = "Zielgruppen: Bitte wählen Sie mindestens eine Rolle aus")
        Set<Rolle> zielgruppen,

        @NotNull(message = "Reihenfolge ist ein Pflichtfeld")
        @Min(value = 0, message = "Reihenfolge muss zwischen 0 und 9999 liegen")
        @Max(value = 9999, message = "Reihenfolge muss zwischen 0 und 9999 liegen")
        Integer reihenfolge,

        boolean aufStart,
        boolean sucheAnbieten,
        boolean aktiv) {
}
