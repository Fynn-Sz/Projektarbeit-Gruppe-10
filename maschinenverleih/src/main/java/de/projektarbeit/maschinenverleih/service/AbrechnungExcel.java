package de.projektarbeit.maschinenverleih.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.service.AbrechnungService.Abrechnung;

/**
 * Schreibt eine {@link Abrechnung} als Excel-Datei mit vier Blaettern: Positionen, Summen je Kunde,
 * Auslastung je Maschine, Stornierungen.
 * <ul>
 *   <li>Betraege sind echte Zahlen mit Waehrungsformat (nicht Text) - die Buchhaltung kann damit rechnen.</li>
 *   <li>Die Summenzeilen sind Excel-Formeln (SUMME), damit jeder die Rechnung in Excel nachpruefen kann.</li>
 *   <li>Kopfzeile fixiert, Autofilter gesetzt.</li>
 *   <li>Texte aus der Datenbank (z. B. Firmennamen) werden immer als Text geschrieben, nie als Formel - ein
 *       Kunde namens "=HYPERLINK(...)" kann so keine Formel in die Datei schmuggeln (Formel-Injektion).</li>
 * </ul>
 */
@Component
public class AbrechnungExcel {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter ZEITPUNKT = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm");

    // Zeile 0: Titel, Zeile 1: Zeitraum/Stand, Zeile 3: Spaltenkoepfe, ab Zeile 4: Daten
    private static final int KOPFZEILE = 3;

    /** Hilfsobjekt mit den Zellformaten einer Arbeitsmappe. */
    private record Formate(CellStyle titel, CellStyle kopf, CellStyle text, CellStyle datum, CellStyle zahl,
            CellStyle euro, CellStyle prozent, CellStyle summeText, CellStyle summeZahl, CellStyle summeEuro) {
    }

    public byte[] erzeuge(Abrechnung a) {
        try (Workbook mappe = new XSSFWorkbook(); var aus = new ByteArrayOutputStream()) {
            Formate f = formate(mappe);
            String zeitraum = "Leistungszeitraum " + DATUM.format(a.von()) + " – " + DATUM.format(a.bis())
                    + " (" + a.tage() + " Tage) · erstellt am " + ZEITPUNKT.format(LocalDateTime.now())
                    + " Uhr · Preise netto zzgl. 19 % MwSt.";

            positionen(mappe, f, a, zeitraum);
            kunden(mappe, f, a, zeitraum);
            maschinen(mappe, f, a, zeitraum);
            stornierungen(mappe, f, a, zeitraum);

            // Formeln beim Oeffnen neu berechnen lassen (POI speichert keine Ergebnisse)
            mappe.setForceFormulaRecalculation(true);
            mappe.write(aus);
            return aus.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Excel-Datei konnte nicht erzeugt werden", e);
        }
    }

    private static void positionen(Workbook mappe, Formate f, Abrechnung a, String zeitraum) {
        String[] spalten = { "Res.-Nr.", "Kunden-Nr.", "Kunde", "Kundentyp", "Inventar-Nr.", "Maschine",
                "Mietbeginn", "Mietende", "Tage im Zeitraum", "Preis/Tag", "Netto", "MwSt. 19 %", "Brutto" };
        int[] breiten = { 10, 13, 34, 15, 13, 30, 12, 12, 10, 12, 13, 13, 13 };
        Sheet blatt = blatt(mappe, f, "Positionen", "Abrechnung – Positionen", zeitraum, spalten, breiten);
        int zeile = KOPFZEILE + 1;
        for (var p : a.positionen()) {
            Row r = blatt.createRow(zeile++);
            zahl(r, 0, p.reservierungId(), f.zahl());
            text(r, 1, p.kundennummer(), f.text());
            text(r, 2, p.kunde(), f.text());
            text(r, 3, p.kundentyp(), f.text());
            text(r, 4, p.inventarnummer(), f.text());
            text(r, 5, p.maschine(), f.text());
            datum(r, 6, p.von(), f.datum());
            datum(r, 7, p.bis(), f.datum());
            zahl(r, 8, p.tageImZeitraum(), f.zahl());
            euro(r, 9, p.tagesmietpreis(), f.euro());
            euro(r, 10, p.netto(), f.euro());
            euro(r, 11, p.mwst(), f.euro());
            euro(r, 12, p.brutto(), f.euro());
        }
        summenzeile(blatt, f, zeile, spalten.length, 8, new int[] { 8 }, new int[] { 10, 11, 12 });
        abschluss(blatt, zeile, spalten.length);
    }

    private static void kunden(Workbook mappe, Formate f, Abrechnung a, String zeitraum) {
        String[] spalten = { "Kunden-Nr.", "Kunde", "Reservierungen", "Miettage", "Netto", "MwSt. 19 %", "Brutto" };
        int[] breiten = { 13, 40, 15, 11, 14, 14, 14 };
        Sheet blatt = blatt(mappe, f, "Summen je Kunde", "Abrechnung – Summen je Kunde (Rechnungsgrundlage)",
                zeitraum, spalten, breiten);
        int zeile = KOPFZEILE + 1;
        for (var k : a.kunden()) {
            Row r = blatt.createRow(zeile++);
            text(r, 0, k.kundennummer(), f.text());
            text(r, 1, k.kunde(), f.text());
            zahl(r, 2, k.anzahl(), f.zahl());
            zahl(r, 3, k.tage(), f.zahl());
            euro(r, 4, k.netto(), f.euro());
            euro(r, 5, k.mwst(), f.euro());
            euro(r, 6, k.brutto(), f.euro());
        }
        summenzeile(blatt, f, zeile, spalten.length, 1, new int[] { 2, 3 }, new int[] { 4, 5, 6 });
        abschluss(blatt, zeile, spalten.length);
    }

    private static void maschinen(Workbook mappe, Formate f, Abrechnung a, String zeitraum) {
        String[] spalten = { "Inventar-Nr.", "Maschine", "Vermietete Tage", "Auslastung", "Umsatz netto" };
        int[] breiten = { 13, 36, 16, 12, 15 };
        Sheet blatt = blatt(mappe, f, "Auslastung je Maschine", "Auslastung je Maschine", zeitraum, spalten, breiten);
        int zeile = KOPFZEILE + 1;
        for (var m : a.maschinen()) {
            Row r = blatt.createRow(zeile++);
            text(r, 0, m.inventarnummer(), f.text());
            text(r, 1, m.maschine(), f.text());
            zahl(r, 2, m.vermieteteTage(), f.zahl());
            // als Anteil (0,5 = 50 %) speichern, damit Excel damit rechnen kann
            Cell c = r.createCell(3);
            c.setCellValue(m.prozent().movePointLeft(2).doubleValue());
            c.setCellStyle(f.prozent());
            euro(r, 4, m.netto(), f.euro());
        }
        summenzeile(blatt, f, zeile, spalten.length, 1, new int[] { 2 }, new int[] { 4 });
        abschluss(blatt, zeile, spalten.length);
    }

    private static void stornierungen(Workbook mappe, Formate f, Abrechnung a, String zeitraum) {
        String[] spalten = { "Res.-Nr.", "Kunden-Nr.", "Kunde", "Maschine", "Mietbeginn", "Mietende" };
        int[] breiten = { 10, 13, 36, 30, 12, 12 };
        Sheet blatt = blatt(mappe, f, "Stornierungen", "Stornierte Reservierungen (nicht berechnet)", zeitraum,
                spalten, breiten);
        int zeile = KOPFZEILE + 1;
        for (var s : a.stornierungen()) {
            Row r = blatt.createRow(zeile++);
            zahl(r, 0, s.reservierungId(), f.zahl());
            text(r, 1, s.kundennummer(), f.text());
            text(r, 2, s.kunde(), f.text());
            text(r, 3, s.maschine(), f.text());
            datum(r, 4, s.von(), f.datum());
            datum(r, 5, s.bis(), f.datum());
        }
        if (a.stornierungen().isEmpty()) {
            text(blatt.createRow(zeile++), 0, "Keine Stornierungen im Zeitraum.", f.text());
        }
        abschluss(blatt, zeile, spalten.length);
    }

    // ---------- Bausteine ----------

    private static Sheet blatt(Workbook mappe, Formate f, String name, String titel, String zeitraum,
            String[] spalten, int[] breiten) {
        Sheet blatt = mappe.createSheet(name);
        text(blatt.createRow(0), 0, titel, f.titel());
        text(blatt.createRow(1), 0, zeitraum, f.text());
        Row kopf = blatt.createRow(KOPFZEILE);
        for (int i = 0; i < spalten.length; i++) {
            text(kopf, i, spalten[i], f.kopf());
            blatt.setColumnWidth(i, breiten[i] * 256);
        }
        blatt.createFreezePane(0, KOPFZEILE + 1);
        return blatt;
    }

    /**
     * Summenzeile mit SUMME-Formeln. {@code beschriftung} = Spalte fuer das Wort "Summe".
     */
    private static void summenzeile(Sheet blatt, Formate f, int zeile, int spaltenAnzahl, int beschriftung,
            int[] zahlSpalten, int[] euroSpalten) {
        Row r = blatt.createRow(zeile);
        for (int i = 0; i < spaltenAnzahl; i++) {
            r.createCell(i).setCellStyle(f.summeText());
        }
        r.getCell(beschriftung).setCellValue("Summe");
        for (int s : zahlSpalten) {
            formel(r, s, zeile, f.summeZahl());
        }
        for (int s : euroSpalten) {
            formel(r, s, zeile, f.summeEuro());
        }
    }

    private static void formel(Row r, int spalte, int summenzeile, CellStyle format) {
        String buchstabe = CellReference.convertNumToColString(spalte);
        Cell c = r.getCell(spalte);
        // Ohne Datenzeilen waere der Bereich leer - dann einfach 0
        c.setCellFormula(summenzeile > KOPFZEILE + 1
                ? "SUM(" + buchstabe + (KOPFZEILE + 2) + ":" + buchstabe + summenzeile + ")"
                : "0");
        c.setCellStyle(format);
    }

    private static void abschluss(Sheet blatt, int letzteDatenzeile, int spaltenAnzahl) {
        int ende = Math.max(letzteDatenzeile - 1, KOPFZEILE);
        blatt.setAutoFilter(new CellRangeAddress(KOPFZEILE, ende, 0, spaltenAnzahl - 1));
    }

    private static void text(Row r, int spalte, String wert, CellStyle format) {
        Cell c = r.createCell(spalte);
        c.setCellValue(wert == null ? "" : wert); // setCellValue(String) = immer Text, nie Formel
        c.setCellStyle(format);
    }

    private static void zahl(Row r, int spalte, long wert, CellStyle format) {
        Cell c = r.createCell(spalte);
        c.setCellValue(wert);
        c.setCellStyle(format);
    }

    private static void euro(Row r, int spalte, BigDecimal wert, CellStyle format) {
        Cell c = r.createCell(spalte);
        c.setCellValue(wert.doubleValue());
        c.setCellStyle(format);
    }

    private static void datum(Row r, int spalte, LocalDate wert, CellStyle format) {
        Cell c = r.createCell(spalte);
        c.setCellValue(wert);
        c.setCellStyle(format);
    }

    private static Formate formate(Workbook mappe) {
        var df = mappe.createDataFormat();

        Font fett = mappe.createFont();
        fett.setBold(true);
        Font gross = mappe.createFont();
        gross.setBold(true);
        gross.setFontHeightInPoints((short) 14);

        CellStyle titel = mappe.createCellStyle();
        titel.setFont(gross);

        CellStyle kopf = mappe.createCellStyle();
        kopf.setFont(fett);
        kopf.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        kopf.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        kopf.setBorderBottom(BorderStyle.THIN);
        kopf.setWrapText(true);

        CellStyle text = mappe.createCellStyle();
        CellStyle datum = mappe.createCellStyle();
        datum.setDataFormat(df.getFormat("dd.mm.yyyy"));
        CellStyle zahl = mappe.createCellStyle();
        zahl.setDataFormat(df.getFormat("0"));
        CellStyle euro = mappe.createCellStyle();
        euro.setDataFormat(df.getFormat("#,##0.00 \"€\""));
        CellStyle prozent = mappe.createCellStyle();
        prozent.setDataFormat(df.getFormat("0.0 %"));

        CellStyle summeText = mappe.createCellStyle();
        summeText.setFont(fett);
        summeText.setBorderTop(BorderStyle.DOUBLE);
        CellStyle summeZahl = mappe.createCellStyle();
        summeZahl.cloneStyleFrom(summeText);
        summeZahl.setDataFormat(df.getFormat("0"));
        CellStyle summeEuro = mappe.createCellStyle();
        summeEuro.cloneStyleFrom(summeText);
        summeEuro.setDataFormat(df.getFormat("#,##0.00 \"€\""));

        return new Formate(titel, kopf, text, datum, zahl, euro, prozent, summeText, summeZahl, summeEuro);
    }

    /** Fuer Tests: Namen der Blaetter in fester Reihenfolge. */
    static final List<String> BLAETTER = List.of("Positionen", "Summen je Kunde", "Auslastung je Maschine",
            "Stornierungen");
}
