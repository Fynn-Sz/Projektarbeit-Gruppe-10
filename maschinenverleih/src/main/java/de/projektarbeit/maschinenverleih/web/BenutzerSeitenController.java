package de.projektarbeit.maschinenverleih.web;

import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.BenutzerResponse;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.security.BenutzerVerwaltungService;

/**
 * Benutzer- und Rollenverwaltung (Ticket 2 zu US 8): Konten anzeigen, anlegen, bearbeiten, (de)aktivieren.
 * Nur fuer den Administrator (BENUTZER_VERWALTEN) - erzwungen durch die URL-Regel /benutzer/** und @PreAuthorize
 * am Service.
 */
@Controller
@RequestMapping("/benutzer")
public class BenutzerSeitenController {

    // Welche Service-Meldung zu welchem Formularfeld gehoert (Anfang der Meldung -> Feld)
    private static final Map<String, String> FELDER = Map.of(
            "Benutzername", "benutzername",
            "Rolle", "rolle",
            "Kunde", "kundeId",
            "Passwort", "passwort",
            "Wiederholung", "passwortWiederholung");

    private final BenutzerVerwaltungService service;
    private final Formularpruefung pruefung;

    public BenutzerSeitenController(BenutzerVerwaltungService service, Formularpruefung pruefung) {
        this.service = service;
        this.pruefung = pruefung;
    }

    @ModelAttribute("seite")
    public String seite() {
        return "benutzer";
    }

    @GetMapping
    public String liste(Model model) {
        model.addAttribute("benutzerliste", service.alle());
        // Gibt es nur noch ein aktives Administratorkonto, wird dessen "Deaktivieren" ausgeblendet
        model.addAttribute("nurEinAdmin", service.anzahlAktiveAdministratoren() <= 1);
        return "benutzer/liste";
    }

    @GetMapping("/neu")
    public String neu(Model model) {
        return formular(model, new BenutzerFormular(), null);
    }

    @PostMapping
    public String anlegen(@ModelAttribute("formular") BenutzerFormular formular, BindingResult ergebnis,
            Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsAnlegenRequest();
        formular.passwoerterVergessen();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                var neu = service.anlegen(request);
                weiterleitung.addFlashAttribute("meldung", "Benutzerkonto „" + neu.benutzername() + "“ ("
                        + neu.rolle().getBezeichnung() + ") wurde angelegt.");
                return "redirect:/benutzer";
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER);
            }
        }
        return formular(model, formular, null);
    }

    @GetMapping("/{id}/bearbeiten")
    public String bearbeiten(@PathVariable Long id, Model model) {
        var benutzer = service.finde(id);
        return formular(model, BenutzerFormular.von(benutzer), benutzer);
    }

    @PostMapping("/{id}")
    public String aendern(@PathVariable Long id, @ModelAttribute("formular") BenutzerFormular formular,
            BindingResult ergebnis, Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsAendernRequest();
        formular.passwoerterVergessen();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                var neu = service.aendern(id, request);
                weiterleitung.addFlashAttribute("meldung",
                        "Änderungen an „" + neu.benutzername() + "“ wurden gespeichert und protokolliert.");
                return "redirect:/benutzer";
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER);
            }
        }
        var benutzer = service.finde(id); // 404, falls es das Konto nicht gibt
        formular.setBenutzername(benutzer.benutzername());
        return formular(model, formular, benutzer);
    }

    @PostMapping("/{id}/deaktivieren")
    public String deaktivieren(@PathVariable Long id, RedirectAttributes weiterleitung) {
        return statusWechseln(id, false, weiterleitung);
    }

    @PostMapping("/{id}/aktivieren")
    public String aktivieren(@PathVariable Long id, RedirectAttributes weiterleitung) {
        return statusWechseln(id, true, weiterleitung);
    }

    private String statusWechseln(Long id, boolean aktiv, RedirectAttributes weiterleitung) {
        try {
            var benutzer = service.statusWechseln(id, aktiv);
            weiterleitung.addFlashAttribute("meldung", aktiv
                    ? "Benutzerkonto „" + benutzer.benutzername() + "“ wurde aktiviert."
                    : "Benutzerkonto „" + benutzer.benutzername() + "“ wurde deaktiviert. "
                            + "Alle Sitzungen dieses Kontos wurden beendet.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/benutzer";
    }

    /** @param benutzer das bearbeitete Konto, {@code null} beim Anlegen */
    private String formular(Model model, BenutzerFormular formular, BenutzerResponse benutzer) {
        model.addAttribute("formular", formular);
        model.addAttribute("benutzer", benutzer);
        model.addAttribute("rollen", Rolle.values());
        model.addAttribute("kunden", service.waehlbareKunden(benutzer == null ? null : benutzer.kundeId()));
        return "benutzer/formular";
    }
}
