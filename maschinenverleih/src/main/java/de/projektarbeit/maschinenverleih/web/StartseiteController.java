package de.projektarbeit.maschinenverleih.web;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.KundeService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.ReservierungService;
import de.projektarbeit.maschinenverleih.service.StandortService;
import de.projektarbeit.maschinenverleih.service.TicketService;

/**
 * Startseite mit Kennzahlen, Schnellsuche und den naechsten Reservierungen.
 * Mitarbeiter: Gesamtbestand und alle Reservierungen. Kunde: nur die EIGENEN Reservierungen -
 * die Daten anderer Kunden werden gar nicht erst geladen (DSGVO).
 */
@Controller
public class StartseiteController {

    private final MaschineService maschineService;
    private final ReservierungService reservierungService;
    private final KundeService kundeService;
    private final KategorieService kategorieService;
    private final StandortService standortService;
    private final TicketService ticketService;
    private final ZugriffsPruefung zugriff;

    public StartseiteController(MaschineService maschineService, ReservierungService reservierungService,
            KundeService kundeService, KategorieService kategorieService, StandortService standortService,
            TicketService ticketService, ZugriffsPruefung zugriff) {
        this.maschineService = maschineService;
        this.reservierungService = reservierungService;
        this.kundeService = kundeService;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
        this.ticketService = ticketService;
        this.zugriff = zugriff;
    }

    @GetMapping("/")
    public String start(Model model) {
        LocalDate heute = LocalDate.now();
        boolean mitarbeiter = zugriff.siehtAlleReservierungen();
        var maschinen = maschineService.alle(null, null);
        // Kunde: ausschliesslich eigene Reservierungen (eigeneKundeId() ist nie null)
        List<ReservierungResponse> reservierungen = mitarbeiter
                ? reservierungService.alle(null)
                : reservierungService.alle(zugriff.eigeneKundeId());
        var aktive = reservierungen.stream()
                .filter(r -> r.status().istAktiv() && !r.bis().isBefore(heute))
                .sorted(Comparator.comparing(ReservierungResponse::von))
                .toList();

        model.addAttribute("seite", "start");
        model.addAttribute("anzahlMaschinen", maschinen.size());
        model.addAttribute("heuteFrei", maschineService.verfuegbare(null, null, heute, heute).size());
        model.addAttribute("aktiveReservierungen", aktive.size());
        model.addAttribute("naechste", aktive.stream().limit(5).toList());
        model.addAttribute("kategorien", kategorieService.alle());
        model.addAttribute("standorte", standortService.alle());
        model.addAttribute("heute", heute);
        // Offene Kundenanfragen: Arbeitsliste der Sachbearbeitung bzw. "wird geprueft" beim Kunden
        model.addAttribute("offeneAnfragen",
                reservierungen.stream().filter(r -> r.status() == ReservierungsStatus.ANGEFRAGT).count());
        if (mitarbeiter) {
            model.addAttribute("inWartung",
                    maschinen.stream().filter(m -> m.status() == MaschinenStatus.IN_WARTUNG).count());
            model.addAttribute("anzahlKunden", kundeService.alle().size());
        }
        // Ticketsystem (US 17): nur fuer Rollen mit Ticket-Berechtigung laden (nicht fuer die Buchhaltung)
        if (zugriff.siehtAlleTickets()) {
            model.addAttribute("ticketKennzahlen", ticketService.kennzahlenMitarbeiter());
        } else if (zugriff.hatEigeneTickets()) {
            model.addAttribute("ticketsWartenAufKunde", ticketService.anzahlWartetAufKunde(zugriff.eigeneKundeId()));
        }
        return "index";
    }
}
