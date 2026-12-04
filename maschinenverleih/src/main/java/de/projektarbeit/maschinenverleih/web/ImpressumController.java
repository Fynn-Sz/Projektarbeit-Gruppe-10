package de.projektarbeit.maschinenverleih.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Impressum (Anbieterkennzeichnung). Fuer alle erreichbar, auch ohne Anmeldung (permitAll in der SecurityConfig),
 * und von jeder Seite ueber die Fusszeile verlinkt.
 */
@Controller
public class ImpressumController {

    @GetMapping("/impressum")
    public String impressum(Model model) {
        model.addAttribute("seite", "impressum");
        return "impressum";
    }
}
