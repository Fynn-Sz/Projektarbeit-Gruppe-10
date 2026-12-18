package de.projektarbeit.maschinenverleih.web;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import de.projektarbeit.maschinenverleih.service.AuswertungService;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Gruppe;
import de.projektarbeit.maschinenverleih.service.AuswertungService.StatusFilter;
import io.swagger.v3.oas.annotations.Hidden;

/**
 * Excel-Download einer Auswertung aus dem Hilfe-Assistenten ("Buchungen 2026 pro Monat").
 * Nur fuer Mitarbeiter, die alle Reservierungen sehen (URL-Regel /auswertung/** und @PreAuthorize am Service);
 * den Umsatz enthaelt die Datei nur mit ABRECHNUNG_EXPORTIEREN. Jeder Export steht im Audit-Log.
 */
@Hidden
@Controller
@RequestMapping("/auswertung")
public class AuswertungController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AuswertungService service;

    public AuswertungController(AuswertungService service) {
        this.service = service;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            @RequestParam Gruppe gruppe,
            @RequestParam(defaultValue = "BESTAETIGT") StatusFilter status) {
        byte[] datei = service.exportiere(von, bis, gruppe, status);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(AuswertungService.dateiname(von, bis, gruppe), StandardCharsets.UTF_8).build().toString())
                // Kundennamen und Umsaetze: nicht im Browser- oder Proxy-Cache ablegen
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(datei);
    }
}
