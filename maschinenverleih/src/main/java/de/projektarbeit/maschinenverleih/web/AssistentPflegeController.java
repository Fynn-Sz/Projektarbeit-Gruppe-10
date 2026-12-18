package de.projektarbeit.maschinenverleih.web;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import de.projektarbeit.maschinenverleih.chat.AssistentPflegeService;
import de.projektarbeit.maschinenverleih.chat.Platzhalter;
import de.projektarbeit.maschinenverleih.model.ChatFaq;
import de.projektarbeit.maschinenverleih.model.ChatHinweis;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.KategorieRepository;
import de.projektarbeit.maschinenverleih.repository.StandortRepository;
import io.swagger.v3.oas.annotations.Hidden;

/**
 * Seite "Hilfe-Assistent pflegen" (Story 16): haeufige Fragen, befristete Hinweise und eigene Begriffe.
 * Nur Administrator und Sachbearbeitung (CHAT_PFLEGEN) - erzwungen durch die URL-Regel /assistent/** und
 * @PreAuthorize am AssistentPflegeService. Jede Aenderung steht im Audit-Log.
 */
@Hidden
@Controller
@RequestMapping("/assistent")
public class AssistentPflegeController {

    private static final Map<String, String> FELDER_FRAGE = Map.of(
            "Frage", "frage",
            "Antwort", "antwort",
            "Schritte", "schritte",
            "Links", "links",
            "Stichwörter", "stichwoerter",
            "Zielgruppen", "zielgruppen",
            "Reihenfolge", "reihenfolge");
    private static final Map<String, String> FELDER_HINWEIS = Map.of(
            "Text", "text",
            "Gültig von", "gueltigVon",
            "Gültig bis", "gueltigBis");
    private static final Map<String, String> FELDER_BEGRIFF = Map.of(
            "Begriff", "begriff",
            "Bedeutung", "bedeutung",
            "Ersatzwort", "ersatz");

    /** Zeilen der Uebersicht - Rollen in fester Reihenfolge, nicht in der zufaelligen der Datenbank. */
    public record FrageZeile(Long id, String frage, String zielgruppen, boolean aktiv, boolean aufStart, int reihenfolge,
            LocalDateTime geaendertAm) {

        static FrageZeile von(ChatFaq f) {
            return new FrageZeile(f.getId(), f.getFrage(), Arrays.stream(Rolle.values())
                    .filter(f.getZielgruppen()::contains).map(Rolle::getBezeichnung).collect(Collectors.joining(", ")),
                    f.isAktiv(), f.isAufStart(), f.getReihenfolge(),
                    f.getGeaendertAm() != null ? f.getGeaendertAm() : f.getErstelltAm());
        }
    }

    public record HinweisZeile(Long id, String text, LocalDate gueltigVon, LocalDate gueltigBis, String status) {

        static HinweisZeile von(ChatHinweis h, LocalDate heute) {
            String status = h.getGueltigBis().isBefore(heute) ? "abgelaufen"
                    : h.getGueltigVon().isAfter(heute) ? "geplant" : "aktiv";
            return new HinweisZeile(h.getId(), h.getText(), h.getGueltigVon(), h.getGueltigBis(), status);
        }
    }

    public record BegriffZeile(Long id, String begriff, String bedeutung, LocalDateTime erstelltAm) {
    }

    /** Auswahl "Bedeutung" im Begriffsformular. */
    public record Auswahl(String wert, String text) {
    }

    private final AssistentPflegeService service;
    private final Formularpruefung pruefung;
    private final KategorieRepository kategorien;
    private final StandortRepository standorte;

    public AssistentPflegeController(AssistentPflegeService service, Formularpruefung pruefung,
            KategorieRepository kategorien, StandortRepository standorte) {
        this.service = service;
        this.pruefung = pruefung;
        this.kategorien = kategorien;
        this.standorte = standorte;
    }

    @ModelAttribute("seite")
    public String seite() {
        return "assistent";
    }

    @GetMapping
    public String uebersicht(Model model) {
        LocalDate heute = LocalDate.now();
        model.addAttribute("fragen", service.alleFragen().stream().map(FrageZeile::von).toList());
        model.addAttribute("hinweise", service.alleHinweise(heute).stream().map(h -> HinweisZeile.von(h, heute)).toList());
        model.addAttribute("begriffe", service.alleBegriffe().stream()
                .map(s -> new BegriffZeile(s.getId(), s.getBegriff(), AssistentPflegeService.bedeutung(s), s.getErstelltAm()))
                .toList());
        return "assistent/uebersicht";
    }

    // ---------- Haeufige Fragen ----------

    @GetMapping("/fragen/neu")
    public String frageNeu(Model model) {
        return frageFormular(model, new AssistentFrageFormular(), null);
    }

    @PostMapping("/fragen")
    public String frageAnlegen(@ModelAttribute("formular") AssistentFrageFormular formular, BindingResult ergebnis,
            Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                var faq = service.frageAnlegen(request);
                weiterleitung.addFlashAttribute("meldung", "Die Frage „" + faq.getFrage() + "“ wurde angelegt. "
                        + (faq.isAktiv() ? "Der Assistent verwendet sie ab sofort." : "Sie ist noch nicht aktiv."));
                return "redirect:/assistent";
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER_FRAGE);
            }
        }
        return frageFormular(model, formular, null);
    }

    @GetMapping("/fragen/{id}/bearbeiten")
    public String frageBearbeiten(@PathVariable Long id, Model model) {
        ChatFaq faq = service.frage(id);
        return frageFormular(model, AssistentFrageFormular.von(faq), faq);
    }

    @PostMapping("/fragen/{id}")
    public String frageAendern(@PathVariable Long id, @ModelAttribute("formular") AssistentFrageFormular formular,
            BindingResult ergebnis, Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                var faq = service.frageAendern(id, request);
                weiterleitung.addFlashAttribute("meldung", "Änderungen an der Frage „" + faq.getFrage()
                        + "“ wurden gespeichert und protokolliert.");
                return "redirect:/assistent";
            } catch (ResponseStatusException e) {
                if (e.getStatusCode().value() == 404) {
                    throw e;
                }
                pruefung.uebernehme(e, ergebnis, FELDER_FRAGE);
            }
        }
        return frageFormular(model, formular, service.frage(id));
    }

    @PostMapping("/fragen/{id}/loeschen")
    public String frageLoeschen(@PathVariable Long id, RedirectAttributes weiterleitung) {
        var faq = service.frageLoeschen(id);
        weiterleitung.addFlashAttribute("meldung", "Die Frage „" + faq.getFrage() + "“ wurde gelöscht.");
        return "redirect:/assistent";
    }

    /** @param faq die bearbeitete Frage, {@code null} beim Anlegen */
    private String frageFormular(Model model, AssistentFrageFormular formular, ChatFaq faq) {
        model.addAttribute("formular", formular);
        model.addAttribute("faq", faq);
        model.addAttribute("rollen", Rolle.values());
        model.addAttribute("platzhalter", Platzhalter.REIHENFOLGE.stream()
                .map(name -> new Auswahl("{" + name + "}", Platzhalter.ALLE.get(name))).toList());
        return "assistent/frage";
    }

    // ---------- Hinweise ----------

    @GetMapping("/hinweise/neu")
    public String hinweisNeu(Model model) {
        return hinweisFormular(model, AssistentHinweisFormular.neu(LocalDate.now()), null);
    }

    @PostMapping("/hinweise")
    public String hinweisAnlegen(@ModelAttribute("formular") AssistentHinweisFormular formular, BindingResult ergebnis,
            Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                service.hinweisAnlegen(request, LocalDate.now());
                weiterleitung.addFlashAttribute("meldung", "Der Hinweis wurde angelegt.");
                return "redirect:/assistent";
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER_HINWEIS);
            }
        }
        return hinweisFormular(model, formular, null);
    }

    @GetMapping("/hinweise/{id}/bearbeiten")
    public String hinweisBearbeiten(@PathVariable Long id, Model model) {
        ChatHinweis hinweis = service.hinweis(id);
        return hinweisFormular(model, AssistentHinweisFormular.von(hinweis), hinweis);
    }

    @PostMapping("/hinweise/{id}")
    public String hinweisAendern(@PathVariable Long id, @ModelAttribute("formular") AssistentHinweisFormular formular,
            BindingResult ergebnis, Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                service.hinweisAendern(id, request, LocalDate.now());
                weiterleitung.addFlashAttribute("meldung", "Änderungen am Hinweis wurden gespeichert und protokolliert.");
                return "redirect:/assistent";
            } catch (ResponseStatusException e) {
                if (e.getStatusCode().value() == 404) {
                    throw e;
                }
                pruefung.uebernehme(e, ergebnis, FELDER_HINWEIS);
            }
        }
        return hinweisFormular(model, formular, service.hinweis(id));
    }

    @PostMapping("/hinweise/{id}/loeschen")
    public String hinweisLoeschen(@PathVariable Long id, RedirectAttributes weiterleitung) {
        service.hinweisLoeschen(id);
        weiterleitung.addFlashAttribute("meldung", "Der Hinweis wurde gelöscht.");
        return "redirect:/assistent";
    }

    private String hinweisFormular(Model model, AssistentHinweisFormular formular, ChatHinweis hinweis) {
        model.addAttribute("formular", formular);
        model.addAttribute("hinweis", hinweis);
        return "assistent/hinweis";
    }

    // ---------- Eigene Begriffe ----------

    @GetMapping("/begriffe/neu")
    public String begriffNeu(Model model) {
        return begriffFormular(model, new AssistentBegriffFormular());
    }

    @PostMapping("/begriffe")
    public String begriffAnlegen(@ModelAttribute("formular") AssistentBegriffFormular formular, BindingResult ergebnis,
            Model model, RedirectAttributes weiterleitung) {
        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            try {
                var begriff = service.begriffAnlegen(request);
                weiterleitung.addFlashAttribute("meldung", "Der Begriff „" + begriff.getBegriff() + "“ wurde angelegt ("
                        + AssistentPflegeService.bedeutung(begriff) + ").");
                return "redirect:/assistent";
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER_BEGRIFF);
            }
        }
        return begriffFormular(model, formular);
    }

    @PostMapping("/begriffe/{id}/loeschen")
    public String begriffLoeschen(@PathVariable Long id, RedirectAttributes weiterleitung) {
        var begriff = service.begriffLoeschen(id);
        weiterleitung.addFlashAttribute("meldung", "Der Begriff „" + begriff.getBegriff() + "“ wurde gelöscht.");
        return "redirect:/assistent";
    }

    private String begriffFormular(Model model, AssistentBegriffFormular formular) {
        model.addAttribute("formular", formular);
        List<Auswahl> kategorieAuswahl = kategorien.findAllByOrderByNameAsc().stream()
                .map(k -> new Auswahl("kategorie-" + k.getId(), k.getName())).toList();
        List<Auswahl> standortAuswahl = standorte.findAllByOrderByNameAsc().stream()
                .map(s -> new Auswahl("standort-" + s.getId(), s.getName())).toList();
        model.addAttribute("kategorien", kategorieAuswahl);
        model.addAttribute("standorte", standortAuswahl);
        return "assistent/begriff";
    }
}
