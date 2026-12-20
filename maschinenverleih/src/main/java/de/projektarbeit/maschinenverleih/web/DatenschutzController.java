package de.projektarbeit.maschinenverleih.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Datenschutzerklaerung (Art. 13 DSGVO). Wie das Impressum fuer alle erreichbar, auch ohne Anmeldung (permitAll in
 * der SecurityConfig), und von jeder Seite ueber die Fusszeile verlinkt.
 * <p>
 * Der Abschnitt fuer die geplante Anmeldung mit Google ist schon vorbereitet, wird aber erst angezeigt, wenn die
 * Funktion live ist: Eine Datenschutzerklaerung darf nur beschreiben, was wirklich passiert. Einschalten ueber
 * app.datenschutz.google-anmeldung. Hintergrund, Quellen und Checkliste: docs/datenschutz.md
 */
@Controller
public class DatenschutzController {

    private final boolean googleAnmeldung;
    private final boolean tickets;

    public DatenschutzController(
            @Value("${app.datenschutz.google-anmeldung:false}") boolean googleAnmeldung,
            @Value("${app.datenschutz.tickets:false}") boolean tickets) {
        this.googleAnmeldung = googleAnmeldung;
        this.tickets = tickets;
    }

    @GetMapping("/datenschutz")
    public String datenschutz(Model model) {
        model.addAttribute("seite", "datenschutz");
        model.addAttribute("googleAnmeldung", googleAnmeldung);
        model.addAttribute("tickets", tickets);
        return "datenschutz";
    }
}
