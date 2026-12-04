package de.projektarbeit.maschinenverleih.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Anmeldeseite. Das Absenden (POST /anmelden) und Abmelden (POST /abmelden) erledigt Spring Security
 * (siehe SecurityConfig) - hier wird nur die Seite angezeigt.
 */
@Controller
public class AnmeldenController {

    @GetMapping("/anmelden")
    public String anmelden() {
        if (AktuellerBenutzerAdvice.aktuellerBenutzer() != null) {
            return "redirect:/";
        }
        return "anmelden";
    }
}
