package de.projektarbeit.maschinenverleih.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;
import de.projektarbeit.maschinenverleih.security.BenutzerKontoService;

/** Eigenes Konto: Passwort ändern. */
@Controller
@RequestMapping("/konto")
public class BenutzerKontoController {

    private final BenutzerKontoService service;

    public BenutzerKontoController(BenutzerKontoService service) {
        this.service = service;
    }

    @ModelAttribute("seite")
    public String seite() {
        return "konto";
    }

    @GetMapping("/passwort")
    public String passwortFormular(@ModelAttribute("formular") PasswortAendernFormular formular) {
        return "konto/passwort";
    }

    @PostMapping("/passwort")
    public String passwortAendern(@ModelAttribute("formular") PasswortAendernFormular formular, BindingResult ergebnis,
            @AuthenticationPrincipal AngemeldeterBenutzer benutzer, RedirectAttributes weiterleitung) {
        if (benutzer == null) {
            return "redirect:/anmelden";
        }
        var fehler = service.aenderePasswort(benutzer.getId(), formular.getAltesPasswort(),
                formular.getNeuesPasswort(), formular.getNeuesPasswortWiederholung());
        // Eingaben sofort vergessen: Passwoerter werden nie zurueck in die Seite geschrieben
        // und landen auch nicht als "abgelehnter Wert" in den Fehlermeldungen
        formular.setAltesPasswort(null);
        formular.setNeuesPasswort(null);
        formular.setNeuesPasswortWiederholung(null);
        if (fehler.isEmpty()) {
            weiterleitung.addFlashAttribute("meldung", "Ihr Passwort wurde geändert.");
            return "redirect:/";
        }
        fehler.forEach(f -> ergebnis.rejectValue(f.feld(), "ungueltig", f.meldung()));
        return "konto/passwort";
    }
}
