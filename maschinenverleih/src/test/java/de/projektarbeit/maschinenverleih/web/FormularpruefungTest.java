package de.projektarbeit.maschinenverleih.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;

import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Die Fehlerliste oben im Formular soll in derselben Reihenfolge stehen wie die Felder - unabhaengig davon,
 * in welcher Reihenfolge der Validator die Verstoesse liefert (er gibt sie als ungeordnete Menge zurueck).
 */
class FormularpruefungTest {

    /** Feldnamen bewusst nicht alphabetisch, damit eine zufaellig alphabetische Sortierung auffaellt. */
    record Anfrage(
            @NotBlank(message = "Zuerst ist ein Pflichtfeld") String zuerst,
            @NotBlank(message = "Mitte ist ein Pflichtfeld") String mitte,
            @NotBlank(message = "B: Danach ist ein Pflichtfeld")
            @Pattern(regexp = "x+", message = "A: Danach darf nur x enthalten") String danach) {
    }

    /** Formularobjekt mit Gettern, wie die Formulare der Weboberflaeche. */
    public static class Formular {
        public String getZuerst() { return ""; }
        public String getMitte() { return ""; }
        public String getDanach() { return ""; }
    }

    @Test
    void fehlerStehenInDerReihenfolgeDerFelderUndSindEindeutig() {
        try (var fabrik = Validation.buildDefaultValidatorFactory()) {
            var pruefung = new Formularpruefung(fabrik.getValidator());
            for (int durchlauf = 0; durchlauf < 20; durchlauf++) {
                var ergebnis = new BeanPropertyBindingResult(new Formular(), "formular");

                pruefung.pruefe(new Anfrage("", "", ""), ergebnis);

                assertThat(ergebnis.getFieldErrors()).extracting(FieldError::getField)
                        .containsExactly("zuerst", "mitte", "danach");
                // Zwei Verstoesse an einem Feld: immer dieselbe Meldung (alphabetisch erste), nie zufaellig
                assertThat(ergebnis.getFieldError("danach").getDefaultMessage())
                        .isEqualTo("A: Danach darf nur x enthalten");
            }
        }
    }
}
