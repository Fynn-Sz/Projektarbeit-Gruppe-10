package de.projektarbeit.maschinenverleih.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;
import de.projektarbeit.maschinenverleih.service.KundeService;

/**
 * "Meine Daten": Ein Kunde sieht seine eigenen Stammdaten - nur lesend (Rechte-Matrix Ticket 2).
 * Aendern duerfen sie nur Administrator und Sachbearbeitung. Die URL-Regel /meine-daten (nur Kunden) steht in der SecurityConfig.
 */
@Controller
public class MeineDatenController {

    private final KundeService kundeService;
    private final ZugriffsPruefung zugriff;

    public MeineDatenController(KundeService kundeService, ZugriffsPruefung zugriff) {
        this.kundeService = kundeService;
        this.zugriff = zugriff;
    }

    @GetMapping("/meine-daten")
    public String meineDaten(Model model) {
        model.addAttribute("seite", "meine-daten");
        model.addAttribute("kunde", kundeService.finde(zugriff.eigeneKundeId()));
        return "konto/meine-daten";
    }
}
