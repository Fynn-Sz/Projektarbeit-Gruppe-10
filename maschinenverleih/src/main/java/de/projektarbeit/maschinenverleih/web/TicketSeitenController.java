package de.projektarbeit.maschinenverleih.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.dto.TicketResponse;
import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.TicketService;
import de.projektarbeit.maschinenverleih.service.TicketService.TicketAnsicht;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Weboberflaeche des Ticketsystems (US 17, Stufe 1 / MVP):
 * <ul>
 *   <li>Kunden melden eigene Anliegen ("Meine Anliegen"), verfolgen den Stand und antworten auf Rueckfragen.</li>
 *   <li>Sachbearbeitung und Administrator bearbeiten alle Tickets, schreiben interne Notizen und erfassen
 *       Rueckgabe-Abweichungen sowie Werkstattauftraege.</li>
 *   <li>Die Buchhaltung hat im MVP keinen Zugriff (SecurityConfig + ZugriffsPruefung + @PreAuthorize).</li>
 * </ul>
 */
@Hidden
@Controller
@RequestMapping("/tickets")
public class TicketSeitenController {

    private static final Map<String, String> FELDER = Map.of(
            "Art", "typ",
            "Kunde", "kundeId",
            "Reservierung", "reservierungId",
            "Maschine", "maschineId",
            "Betreff", "betreff",
            "Beschreibung", "beschreibung");

    private final TicketService ticketService;
    private final ReservierungService reservierungService;
    private final KundeService kundeService;
    private final MaschineService maschineService;
    private final Formularpruefung pruefung;
    private final TicketDrossel ticketDrossel;
    private final ZugriffsPruefung zugriff;

    public TicketSeitenController(TicketService ticketService, ReservierungService reservierungService,
            KundeService kundeService, MaschineService maschineService, Formularpruefung pruefung,
            TicketDrossel ticketDrossel, ZugriffsPruefung zugriff) {
        this.ticketService = ticketService;
        this.reservierungService = reservierungService;
        this.kundeService = kundeService;
        this.maschineService = maschineService;
        this.pruefung = pruefung;
        this.ticketDrossel = ticketDrossel;
        this.zugriff = zugriff;
    }

    @ModelAttribute("seite")
    public String seite() {
        return "tickets";
    }

    // ---------- Liste ----------

    @GetMapping
    public String liste(@RequestParam(required = false) String ansicht,
            @RequestParam(required = false) String typ, Model model) {
        model.addAttribute("heute", LocalDate.now());
        if (zugriff.siehtAlleTickets()) {
            TicketAnsicht aktiveAnsicht = TicketAnsicht.ausParameter(ansicht);
            TicketTyp aktiverTyp = typAusParameter(typ);
            model.addAttribute("mitarbeiterSicht", true);
            model.addAttribute("darfBearbeiten", zugriff.bearbeitetAlleTickets());
            model.addAttribute("ansicht", aktiveAnsicht);
            model.addAttribute("ansichten", TicketAnsicht.values());
            model.addAttribute("typ", aktiverTyp);
            model.addAttribute("typen", TicketTyp.values());
            model.addAttribute("tickets", ticketService.alle(aktiveAnsicht, aktiverTyp));
            model.addAttribute("gefiltert", aktiveAnsicht != TicketAnsicht.OFFEN || aktiverTyp != null);
        } else {
            List<TicketResponse> eigene = ticketService.eigene(zugriff.eigeneKundeId());
            model.addAttribute("mitarbeiterSicht", false);
            model.addAttribute("keineAnliegen", eigene.isEmpty());
            model.addAttribute("offeneAnliegen", eigene.stream()
                    .filter(t -> t.status() != TicketStatus.GESCHLOSSEN).toList());
            model.addAttribute("abgeschlosseneAnliegen", eigene.stream()
                    .filter(t -> t.status() == TicketStatus.GESCHLOSSEN).toList());
        }
        return "tickets/liste";
    }

    // ---------- Typauswahl und Formular ----------

    @GetMapping("/neu")
    public String neu(@RequestParam(required = false) TicketTyp typ,
            @RequestParam(required = false) Long reservierung,
            @RequestParam(required = false) Long maschine,
            @RequestParam(required = false) String kanal,
            Model model) {
        if (typ != null) {
            zugriff.pruefeTicketTypErlaubt(typ);
        }
        ReservierungResponse vorgewaehlteReservierung = null;
        if (reservierung != null) {
            vorgewaehlteReservierung = reservierungService.finde(reservierung);
            zugriff.pruefeTicketReservierung(vorgewaehlteReservierung.kundeId(), reservierung);
        }
        if (maschine != null && !zugriff.bearbeitetAlleTickets()) {
            // Eine direkte Maschinenauswahl gibt es nur beim internen Werkstattauftrag
            zugriff.pruefeTicketTypErlaubt(TicketTyp.WERKSTATT);
        }

        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        if (typ == null) {
            model.addAttribute("mitarbeiterSicht", mitarbeiter);
            model.addAttribute("kundenTypen", TicketTyp.kundenTypen());
            model.addAttribute("interneTypen", mitarbeiter ? TicketTyp.interneTypen() : List.of());
            model.addAttribute("reservierung", reservierung);
            model.addAttribute("maschine", maschine);
            model.addAttribute("kanal", kanal);
            return "tickets/typauswahl";
        }

        var formular = new TicketFormular();
        formular.setTyp(typ);
        formular.setKanal(kanal);
        formular.setPrioritaet(TicketPrioritaet.berechne(typ, false, false));
        if (vorgewaehlteReservierung != null && typ != TicketTyp.WERKSTATT) {
            formular.setReservierungId(vorgewaehlteReservierung.id());
            if (mitarbeiter && !typ.nurIntern()) {
                formular.setKundeId(vorgewaehlteReservierung.kundeId());
            }
        }
        if (maschine != null && typ == TicketTyp.WERKSTATT) {
            maschineService.finde(maschine);
            formular.setMaschineId(maschine);
        }
        return befuelleFormular(model, formular);
    }

    @PostMapping
    public String anlegen(@ModelAttribute("formular") TicketFormular formular, BindingResult ergebnis,
            Model model, RedirectAttributes weiterleitung, HttpServletResponse response) {
        // Sicherheitspruefungen vor der Formularvalidierung: fremde IDs und interne Typen -> 403 + Audit
        zugriff.pruefeTicketTypErlaubt(formular.getTyp());
        zugriff.kundeFuerTicket(formular.getKundeId());
        if (!zugriff.bearbeitetAlleTickets() && formular.getReservierungId() != null) {
            var res = reservierungService.finde(formular.getReservierungId());
            zugriff.pruefeTicketReservierung(res.kundeId(), res.id());
        }

        var request = formular.alsRequest();
        pruefung.pruefe(request, ergebnis);
        if (!ergebnis.hasErrors()) {
            boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
            if (!mitarbeiter && !ticketDrossel.erlaubt(aktuellerBenutzername())) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                ergebnis.reject("drossel", "Sie haben in der letzten Stunde bereits 10 Anliegen gemeldet. "
                        + "Bitte warten Sie etwas, bevor Sie ein weiteres Anliegen absenden.");
                return befuelleFormular(model, formular);
            }
            try {
                var angelegt = ticketService.anlegen(request, formular.getKanal());
                weiterleitung.addFlashAttribute("meldung", mitarbeiter
                        ? "Ticket Nr. " + angelegt.id() + " wurde angelegt."
                        : "Ihr Anliegen Nr. " + angelegt.id() + " ist eingegangen.");
                return "redirect:/tickets/" + angelegt.id();
            } catch (ResponseStatusException e) {
                pruefung.uebernehme(e, ergebnis, FELDER);
            }
        }
        if (formular.getTyp() == null) {
            formular.setTyp(TicketTyp.FRAGE);
        }
        return befuelleFormular(model, formular);
    }

    private String befuelleFormular(Model model, TicketFormular formular) {
        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        TicketTyp typ = formular.getTyp();
        model.addAttribute("mitarbeiterSicht", mitarbeiter);
        model.addAttribute("formular", formular);
        model.addAttribute("typ", typ);
        model.addAttribute("prioritaeten", TicketPrioritaet.values());

        if (typ == TicketTyp.WERKSTATT) {
            model.addAttribute("maschinen", maschineService.alle(null, null));
        } else if (typ == TicketTyp.RUECKGABE) {
            model.addAttribute("reservierungen", reservierungService.alle(null, ReservierungsStatus.BESTAETIGT));
        } else if (mitarbeiter) {
            model.addAttribute("kunden", kundeService.alle());
            model.addAttribute("reservierungen", reservierungService.alle(null));
        } else {
            model.addAttribute("reservierungen", reservierungService.alle(zugriff.eigeneKundeId()));
        }
        return "tickets/neu";
    }

    // ---------- Detail und Aktionen ----------

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        boolean mitarbeiter = zugriff.siehtAlleTickets();
        var ticket = ticketService.finde(id, mitarbeiter);
        zugriff.pruefeTicketLesezugriff(ticket.kundeId(), id);

        model.addAttribute("mitarbeiterSicht", mitarbeiter);
        model.addAttribute("darfBearbeiten", zugriff.bearbeitetAlleTickets());
        model.addAttribute("darfStammdatenBearbeiten", zugriff.hat(Berechtigung.STAMMDATEN_BEARBEITEN));
        model.addAttribute("ticket", ticket);
        model.addAttribute("nachrichten", ticketService.nachrichten(id, mitarbeiter));
        model.addAttribute("heute", LocalDate.now());
        if (zugriff.bearbeitetAlleTickets() && ticket.status() != TicketStatus.GESCHLOSSEN) {
            model.addAttribute("bearbeiterListe", ticketService.bearbeiter());
            model.addAttribute("prioritaeten", TicketPrioritaet.values());
        }
        return "tickets/detail";
    }

    @PostMapping("/{id}/antwort")
    public String antwort(@PathVariable Long id,
            @RequestParam(required = false) String text,
            @RequestParam(defaultValue = "false") boolean warten,
            RedirectAttributes weiterleitung) {
        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        try {
            if (mitarbeiter) {
                ticketService.antwortVonMitarbeiter(id, text, warten);
                weiterleitung.addFlashAttribute("meldung", "Antwort für den Kunden wurde gespeichert.");
            } else {
                ticketService.antwortVonKunde(id, text);
                weiterleitung.addFlashAttribute("meldung", "Ihre Nachricht wurde gesendet.");
            }
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            if (mitarbeiter) {
                weiterleitung.addFlashAttribute("antwortText", text);
                weiterleitung.addFlashAttribute("antwortWarten", warten);
            } else {
                weiterleitung.addFlashAttribute("kundenAntwortText", text);
            }
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/notiz")
    public String notiz(@PathVariable Long id, @RequestParam(required = false) String text,
            RedirectAttributes weiterleitung) {
        try {
            ticketService.notiz(id, text);
            weiterleitung.addFlashAttribute("meldung", "Interne Notiz wurde gespeichert.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            weiterleitung.addFlashAttribute("notizText", text);
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/uebernehmen")
    public String uebernehmen(@PathVariable Long id, RedirectAttributes weiterleitung) {
        try {
            ticketService.uebernehmen(id);
            weiterleitung.addFlashAttribute("meldung", "Sie haben Ticket Nr. " + id + " übernommen.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/zuweisen")
    public String zuweisen(@PathVariable Long id, @RequestParam(required = false) Long bearbeiterId,
            RedirectAttributes weiterleitung) {
        try {
            var geaendert = ticketService.zuweisen(id, bearbeiterId);
            weiterleitung.addFlashAttribute("meldung",
                    "Ticket Nr. " + id + " wurde " + geaendert.zustaendig() + " zugewiesen.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/prioritaet")
    public String prioritaet(@PathVariable Long id, @RequestParam(required = false) TicketPrioritaet prioritaet,
            RedirectAttributes weiterleitung) {
        try {
            var geaendert = ticketService.prioritaetAendern(id, prioritaet);
            weiterleitung.addFlashAttribute("meldung",
                    "Priorität wurde auf „" + geaendert.prioritaet().getBezeichnung() + "“ geändert.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/loesen")
    public String loesen(@PathVariable Long id, @RequestParam(required = false) String loesung,
            RedirectAttributes weiterleitung) {
        try {
            ticketService.loesen(id, loesung);
            weiterleitung.addFlashAttribute("meldung", "Ticket Nr. " + id + " wurde als gelöst markiert.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            weiterleitung.addFlashAttribute("loesungText", loesung);
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/wiedereroeffnen")
    public String wiederOeffnen(@PathVariable Long id, @RequestParam(required = false) String grund,
            RedirectAttributes weiterleitung) {
        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        try {
            ticketService.wiederOeffnen(id, grund);
            weiterleitung.addFlashAttribute("meldung", mitarbeiter
                    ? "Ticket Nr. " + id + " wurde wieder geöffnet."
                    : "Ihr Anliegen Nr. " + id + " wurde wieder geöffnet.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            weiterleitung.addFlashAttribute("wiederOeffnenText", grund);
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/schliessen")
    public String schliessen(@PathVariable Long id, @RequestParam(required = false) String abschlussgrund,
            RedirectAttributes weiterleitung) {
        try {
            ticketService.schliessen(id, abschlussgrund);
            weiterleitung.addFlashAttribute("meldung", "Ticket Nr. " + id + " wurde geschlossen.");
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            weiterleitung.addFlashAttribute("abschlussgrundText", abschlussgrund);
        }
        return "redirect:/tickets/" + id;
    }

    private static TicketTyp typAusParameter(String wert) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        try {
            return TicketTyp.valueOf(wert.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unbekannte Vorgangsart");
        }
    }

    private static String aktuellerBenutzername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
