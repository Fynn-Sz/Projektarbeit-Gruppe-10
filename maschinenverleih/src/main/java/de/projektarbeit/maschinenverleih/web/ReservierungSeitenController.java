package de.projektarbeit.maschinenverleih.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.MaschineResponse;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import de.projektarbeit.maschinenverleih.service.TicketService;
import de.projektarbeit.maschinenverleih.service.mail.MailService;

/**
 * US 1: Verfuegbarkeitssuche -> Maschine auswaehlen -> reservieren -> Bestaetigung.
 * Ticket 2 zu US 8: Administrator und Sachbearbeitung buchen fuer jeden Kunden (sofort verbindlich) und stornieren
 * jede Reservierung. Ein Kunde stellt eine ANFRAGE, die die Sachbearbeitung bestaetigt oder mit Begruendung ablehnt.
 * Die Buchhaltung sieht alle Reservierungen, aendert aber keine. Ein Kunde bucht nur fuer sich selbst und
 * sieht/storniert nur eigene Reservierungen (ZugriffsPruefung).
 */
@Controller
public class ReservierungSeitenController {

    /** Ein Suchtreffer mit dem Gesamtpreis fuer den gesuchten Zeitraum. */
    public record Treffer(MaschineResponse maschine, BigDecimal gesamtpreis) {
    }

    private final MaschineService maschineService;
    private final ReservierungService reservierungService;
    private final KundeService kundeService;
    private final KategorieService kategorieService;
    private final StandortService standortService;
    private final TicketService ticketService;
    private final Formularpruefung pruefung;
    private final MailService mailService;
    private final ZugriffsPruefung zugriff;

    public ReservierungSeitenController(MaschineService maschineService, ReservierungService reservierungService,
            KundeService kundeService, KategorieService kategorieService, StandortService standortService,
            TicketService ticketService, Formularpruefung pruefung, MailService mailService, ZugriffsPruefung zugriff) {
        this.maschineService = maschineService;
        this.reservierungService = reservierungService;
        this.kundeService = kundeService;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
        this.ticketService = ticketService;
        this.pruefung = pruefung;
        this.mailService = mailService;
        this.zugriff = zugriff;
    }

    @GetMapping("/suche")
    public String suche(@RequestParam(required = false) Long kategorieId,
            @RequestParam(required = false) Long standortId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            Model model) {
        LocalDate heute = LocalDate.now();
        model.addAttribute("seite", "suche");
        model.addAttribute("kategorien", kategorieService.alle());
        model.addAttribute("standorte", standortService.alle());
        model.addAttribute("kategorieId", kategorieId);
        model.addAttribute("standortId", standortId);
        model.addAttribute("von", von);
        model.addAttribute("bis", bis);
        model.addAttribute("heute", heute);

        if (von == null && bis == null) {
            return "suche"; // Seite zum ersten Mal geoeffnet - noch keine Suche
        }
        if (von == null || bis == null) {
            model.addAttribute("fehler", "Bitte Start- und Enddatum angeben.");
        } else if (von.isBefore(heute)) {
            model.addAttribute("fehler", "Das Startdatum darf nicht in der Vergangenheit liegen.");
        } else {
            try {
                long tage = mietTage(von, bis);
                var treffer = maschineService.verfuegbare(kategorieId, standortId, von, bis).stream()
                        .map(m -> new Treffer(m, m.tagesmietpreis().multiply(BigDecimal.valueOf(tage))))
                        .toList();
                model.addAttribute("treffer", treffer);
                model.addAttribute("tage", tage);
            } catch (ResponseStatusException e) {
                model.addAttribute("fehler", e.getReason());
            }
        }
        return "suche";
    }

    @GetMapping("/reservieren")
    public String reservierenFormular(@RequestParam Long maschineId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            @RequestParam(required = false) Long kundeId, Model model) {
        // Kunde: bucht immer fuer sich selbst - eine fremde kundeId wird abgelehnt (403 + Audit)
        befuelleReservierung(model, maschineId, von, bis, zugriff.kundeFuerBuchung(kundeId));
        return "reservierungen/reservieren";
    }

    @PostMapping("/reservieren")
    public String reservieren(@RequestParam Long maschineId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            @RequestParam(required = false) Long kundeId, Model model, RedirectAttributes weiterleitung) {
        // Kunde: Gebucht wird zwingend mit der eigenen Kunden-ID, auch wenn das Formular manipuliert wurde
        kundeId = zugriff.kundeFuerBuchung(kundeId);
        var request = new ReservierungRequest(kundeId, maschineId, von, bis);
        var meldungen = pruefung.meldungen(request);
        if (!meldungen.isEmpty()) {
            model.addAttribute("fehler", meldungen);
            befuelleReservierung(model, maschineId, von, bis, kundeId);
            return "reservierungen/reservieren";
        }
        try {
            // Mitarbeiter buchen sofort verbindlich, Kunden stellen eine Anfrage (Freigabe durch die Sachbearbeitung)
            var reservierung = zugriff.bearbeitetAlleReservierungen()
                    ? reservierungService.reservieren(request)
                    : reservierungService.anfragen(request);
            weiterleitung.addFlashAttribute("neu", true);
            return "redirect:/reservierungen/" + reservierung.id();
        } catch (ResponseStatusException e) {
            // z. B. 409: jemand anderes war schneller - Meldung auf derselben Seite anzeigen
            model.addAttribute("fehler", List.of(e.getReason()));
            befuelleReservierung(model, maschineId, von, bis, kundeId);
            return "reservierungen/reservieren";
        }
    }

    @GetMapping("/reservierungen")
    public String reservierungen(@RequestParam(required = false) Long kundeId,
            @RequestParam(required = false) ReservierungsStatus status, Model model) {
        model.addAttribute("seite", "reservierungen");
        model.addAttribute("heute", LocalDate.now());
        model.addAttribute("status", status);
        model.addAttribute("statusWerte", ReservierungsStatus.values());
        if (zugriff.siehtAlleReservierungen()) {
            model.addAttribute("reservierungen", reservierungService.alle(kundeId, status));
            model.addAttribute("kunden", kundeService.alle());
            model.addAttribute("kundeId", kundeId);
        } else {
            // Kunde: nur eigene Reservierungen, keine Kundenliste; ?kundeId=<fremd> -> 403 + Audit
            model.addAttribute("reservierungen", reservierungService.alle(zugriff.kundeFuerListe(kundeId), status));
        }
        return "reservierungen/liste";
    }

    @GetMapping("/reservierungen/{id}")
    public String reservierung(@PathVariable Long id, Model model) {
        var reservierung = reservierungService.finde(id);
        // Fremde Reservierung eines anderen Kunden -> 403 + Audit (IDOR-Schutz)
        zugriff.pruefeLesezugriff(reservierung.kundeId(), "reservierung", id);
        model.addAttribute("seite", "reservierungen");
        model.addAttribute("reservierung", reservierung);
        // Fuer den Hinweis auf der Bestaetigungsseite: geht eine Mail raus - und wohin?
        model.addAttribute("kundenEmail", kundeService.finde(reservierung.kundeId()).email());
        model.addAttribute("mailAktiv", mailService.istVersandBereit());
        // Tickets zu dieser Reservierung (nicht fuer die Buchhaltung)
        if (zugriff.siehtAlleTickets() || zugriff.hatEigeneTickets()) {
            model.addAttribute("reservierungsTickets", ticketService.zuReservierung(id, zugriff.siehtAlleTickets()));
        }
        return "reservierungen/detail";
    }

    @PostMapping("/reservierungen/{id}/stornieren")
    public String stornieren(@PathVariable Long id, RedirectAttributes weiterleitung) {
        try {
            // Vor dem Stornieren: gehoert die Reservierung dem angemeldeten Kunden? Sonst 403 + Audit
            // (die AccessDeniedException wird hier bewusst NICHT abgefangen)
            var vorher = reservierungService.finde(id);
            zugriff.pruefeSchreibzugriff(vorher.kundeId(), "reservierung", id);
            // Eine offene Anfrage zieht nur der Kunde selbst zurueck. Mitarbeiter entscheiden darueber -
            // mit Begruendung fuer den Kunden (ablehnen) statt mit einer kommentarlosen Stornierung.
            if (vorher.status() == ReservierungsStatus.ANGEFRAGT && zugriff.bearbeitetAlleReservierungen()) {
                weiterleitung.addFlashAttribute("fehlermeldung",
                        "Offene Anfragen bitte bestätigen oder mit Begründung ablehnen.");
                return "redirect:/reservierungen/" + id;
            }
            var storniert = reservierungService.stornieren(id);
            String email = kundeService.finde(storniert.kundeId()).email();
            String mailHinweis = mailService.istVersandBereit() && email != null && !email.isBlank()
                    ? " Eine Stornierungsbestätigung wird per E-Mail an " + email + " gesendet."
                    : "";
            weiterleitung.addFlashAttribute("meldung", (vorher.status() == ReservierungsStatus.ANGEFRAGT
                    ? "Anfrage #" + id + " wurde zurückgezogen."
                    : "Reservierung #" + id + " wurde storniert.")
                    + " Die Maschine ist im Zeitraum wieder frei." + mailHinweis);
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/reservierungen/" + id;
    }

    /** Sachbearbeitung gibt eine Kundenanfrage frei (Berechtigung RESERVIERUNGEN_FREIGEBEN, SecurityConfig + Service). */
    @PostMapping("/reservierungen/{id}/bestaetigen")
    public String bestaetigen(@PathVariable Long id, RedirectAttributes weiterleitung) {
        try {
            var r = reservierungService.bestaetigen(id);
            weiterleitung.addFlashAttribute("meldung", "Anfrage #" + id + " wurde bestätigt. " + r.kunde()
                    + mailHinweis(r.kundeId(), " erhält die Reservierungsbestätigung per E-Mail.", " ist jetzt verbindlich reserviert."));
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
        }
        return "redirect:/reservierungen/" + id;
    }

    /** Ablehnen nur mit Begruendung - die sieht der Kunde in der Mail und auf seiner Reservierung. */
    @PostMapping("/reservierungen/{id}/ablehnen")
    public String ablehnen(@PathVariable Long id, @RequestParam(required = false) String grund,
            RedirectAttributes weiterleitung) {
        try {
            var r = reservierungService.ablehnen(id, grund);
            weiterleitung.addFlashAttribute("meldung", "Anfrage #" + id + " wurde abgelehnt. " + r.kunde()
                    + mailHinweis(r.kundeId(), " wird per E-Mail mit Ihrer Begründung informiert.", " sieht die Begründung in der Reservierung."));
        } catch (ResponseStatusException e) {
            weiterleitung.addFlashAttribute("fehlermeldung", e.getReason());
            weiterleitung.addFlashAttribute("grund", grund);
        }
        return "redirect:/reservierungen/" + id;
    }

    private String mailHinweis(Long kundeId, String mitMail, String ohneMail) {
        String email = kundeService.finde(kundeId).email();
        return mailService.istVersandBereit() && email != null && !email.isBlank() ? mitMail : ohneMail;
    }

    private void befuelleReservierung(Model model, Long maschineId, LocalDate von, LocalDate bis, Long kundeId) {
        var maschine = maschineService.finde(maschineId);
        long tage = Math.max(mietTage(von, bis), 0);
        model.addAttribute("seite", "suche");
        model.addAttribute("maschine", maschine);
        model.addAttribute("von", von);
        model.addAttribute("bis", bis);
        model.addAttribute("tage", tage);
        model.addAttribute("gesamtpreis", maschine.tagesmietpreis().multiply(BigDecimal.valueOf(tage)));
        model.addAttribute("kundeId", kundeId);
        if (zugriff.bearbeitetAlleReservierungen()) {
            model.addAttribute("kunden", kundeService.alle());
        } else {
            // Kunde: keine Kundenliste - nur die eigenen Daten zur Anzeige "Buchung für ..."
            model.addAttribute("eigenerKunde", kundeService.finde(zugriff.eigeneKundeId()));
        }
    }

    // von und bis zaehlen beide als Miettag (wie in ReservierungResponse)
    private static long mietTage(LocalDate von, LocalDate bis) {
        return ChronoUnit.DAYS.between(von, bis) + 1;
    }
}
