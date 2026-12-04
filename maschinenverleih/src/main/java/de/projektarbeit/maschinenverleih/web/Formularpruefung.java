package de.projektarbeit.maschinenverleih.web;

import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/**
 * Bruecke zwischen den Pruefregeln der Request-Records und den Fehlermeldungen im HTML-Formular.
 */
@Component
public class Formularpruefung {

    private final Validator validator;

    public Formularpruefung(Validator validator) {
        this.validator = validator;
    }

    /**
     * Prueft den Request und haengt jeden Fehler an das gleichnamige Formularfeld.
     * Der Validator liefert die Verstoesse ungeordnet - sortiert wird nach der Reihenfolge der Felder im
     * Request-Record (= Reihenfolge im Formular), damit die Fehlerliste oben im Formular von oben nach unten
     * zu den Feldern passt. Mehrere Verstoesse an einem Feld: immer derselbe (alphabetisch erste) wird gemeldet.
     */
    public void pruefe(Object request, BindingResult ergebnis) {
        List<String> reihenfolge = feldReihenfolge(request.getClass());
        validator.validate(request).stream()
                .sorted(Comparator.<ConstraintViolation<Object>>comparingInt(
                                v -> position(reihenfolge, v.getPropertyPath().toString()))
                        .thenComparing(ConstraintViolation::getMessage))
                .forEach(verstoss -> {
                    String feld = verstoss.getPropertyPath().toString();
                    // Feld hat schon einen Fehler (z. B. Text statt Zahl) - nicht doppelt melden
                    if (ergebnis.getFieldErrorCount(feld) == 0) {
                        ergebnis.rejectValue(feld, "ungueltig", verstoss.getMessage());
                    }
                });
    }

    /** Nur die Meldungen - fuer Formulare ohne Formularobjekt (z. B. Reservierung). */
    public List<String> meldungen(Object request) {
        return validator.validate(request).stream().map(ConstraintViolation::getMessage).sorted().toList();
    }

    /**
     * Fachliche Fehler aus dem Service (z. B. 409 "Inventarnummer bereits vergeben") anzeigen:
     * direkt am passenden Feld, sonst als allgemeine Meldung oben im Formular.
     *
     * @param felder Anfang der Meldung -> Formularfeld, z. B. "Inventarnummer" -> "inventarnummer"
     */
    public void uebernehme(ResponseStatusException fehler, BindingResult ergebnis, Map<String, String> felder) {
        String meldung = fehler.getReason();
        for (var eintrag : felder.entrySet()) {
            if (meldung != null && meldung.startsWith(eintrag.getKey())) {
                ergebnis.rejectValue(eintrag.getValue(), "fachlich", meldung);
                return;
            }
        }
        ergebnis.reject("fachlich", meldung);
    }

    /** Feldnamen in der deklarierten Reihenfolge (Record-Komponenten, sonst Attribute der Klasse). */
    private static List<String> feldReihenfolge(Class<?> typ) {
        if (typ.isRecord()) {
            return Arrays.stream(typ.getRecordComponents()).map(RecordComponent::getName).toList();
        }
        return Arrays.stream(typ.getDeclaredFields()).map(Field::getName).toList();
    }

    /** Position des Feldes; bei Pfaden wie "adresse.plz" zaehlt der erste Teil. Unbekannte Felder ans Ende. */
    private static int position(List<String> reihenfolge, String pfad) {
        int index = reihenfolge.indexOf(pfad.split("[.\\[]", 2)[0]);
        return index < 0 ? Integer.MAX_VALUE : index;
    }
}
