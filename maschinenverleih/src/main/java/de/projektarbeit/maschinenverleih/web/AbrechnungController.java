package de.projektarbeit.maschinenverleih.web;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.service.AbrechnungService;

/**
 * Abrechnung fuer Buchhaltung und Administrator: Zeitraum waehlen, Vorschau ansehen, als Excel herunterladen.
 * Nur mit der Berechtigung ABRECHNUNG_EXPORTIEREN - erzwungen durch die URL-Regel /abrechnung/** und
 * @PreAuthorize am AbrechnungService.
 */
@Controller
@RequestMapping("/abrechnung")
public class AbrechnungController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AbrechnungService service;

    public AbrechnungController(AbrechnungService service) {
        this.service = service;
    }

    /** Ohne Zeitraum: Vorbelegung mit dem letzten abgeschlossenen Monat. */
    @GetMapping
    public String seite(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            Model model) {
        YearMonth vormonat = YearMonth.now().minusMonths(1);
        boolean ersterAufruf = von == null && bis == null;
        if (ersterAufruf) {
            von = vormonat.atDay(1);
            bis = vormonat.atEndOfMonth();
        }
        model.addAttribute("seite", "abrechnung");
        model.addAttribute("von", von);
        model.addAttribute("bis", bis);
        YearMonth dieser = YearMonth.now();
        model.addAttribute("vormonatVon", vormonat.atDay(1));
        model.addAttribute("vormonatBis", vormonat.atEndOfMonth());
        model.addAttribute("dieserMonatVon", dieser.atDay(1));
        model.addAttribute("dieserMonatBis", dieser.atEndOfMonth());
        model.addAttribute("jahrVon", LocalDate.now().withDayOfYear(1));
        model.addAttribute("jahrBis", LocalDate.now().withDayOfYear(1).plusYears(1).minusDays(1));
        try {
            model.addAttribute("abrechnung", service.erstelle(von, bis));
        } catch (ResponseStatusException e) {
            model.addAttribute("fehler", e.getReason());
        }
        return "abrechnung";
    }

    /** Excel-Datei zum Herunterladen. Jeder Export steht im Audit-Log. */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis) {
        byte[] datei = service.exportiere(von, bis);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(AbrechnungService.dateiname(von, bis), StandardCharsets.UTF_8).build().toString())
                // Umsaetze und Kundendaten: nicht im Browser- oder Proxy-Cache ablegen
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(datei);
    }
}
