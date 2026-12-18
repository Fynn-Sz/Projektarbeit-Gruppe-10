package de.projektarbeit.maschinenverleih.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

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
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.service.AuswertungService.Auswertung;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Zeile;

/**
 * Schreibt eine {@link Auswertung} als Excel-Datei mit einem Blatt "Auswertung".
 * <ul>
 *   <li>Zahlen und Betraege sind echte Zahlen (nicht Text) - man kann in Excel damit weiterrechnen.</li>
 *   <li>Die Summenzeile steht als Wert in der Datei, nicht als Formel: Bei Monaten und Quartalen zaehlt eine
 *       Reservierung ueber einen Monatswechsel in beiden Zeilen, in der Summe aber nur einmal.</li>
 *   <li>Texte aus der Datenbank (Kunden, Maschinen) werden immer als Text geschrieben, nie als Formel -
 *       keine Formel-Injektion.</li>
 * </ul>
 */
@Component
public class AuswertungExcel {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter ZEITPUNKT = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm");

    // Zeile 0: Titel, 1: Zeitraum/Stand, 2: Regel, 4: Spaltenkoepfe, ab 5: Daten
    private static final int KOPFZEILE = 4;

    public byte[] erzeuge(Auswertung a) {
        try (Workbook mappe = new XSSFWorkbook(); var aus = new ByteArrayOutputStream()) {
            var df = mappe.createDataFormat();
            Font fett = mappe.createFont();
            fett.setBold(true);
            Font gross = mappe.createFont();
            gross.setBold(true);
            gross.setFontHeightInPoints((short) 14);

            CellStyle titel = mappe.createCellStyle();
            titel.setFont(gross);
            CellStyle text = mappe.createCellStyle();
            CellStyle kopf = mappe.createCellStyle();
            kopf.setFont(fett);
            kopf.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            kopf.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            kopf.setBorderBottom(BorderStyle.THIN);
            kopf.setWrapText(true);
            CellStyle zahl = mappe.createCellStyle();
            zahl.setDataFormat(df.getFormat("#,##0"));
            CellStyle euro = mappe.createCellStyle();
            euro.setDataFormat(df.getFormat("#,##0.00 \"€\""));
            CellStyle summeText = mappe.createCellStyle();
            summeText.setFont(fett);
            summeText.setBorderTop(BorderStyle.DOUBLE);
            CellStyle summeZahl = mappe.createCellStyle();
            summeZahl.cloneStyleFrom(summeText);
            summeZahl.setDataFormat(df.getFormat("#,##0"));
            CellStyle summeEuro = mappe.createCellStyle();
            summeEuro.cloneStyleFrom(summeText);
            summeEuro.setDataFormat(df.getFormat("#,##0.00 \"€\""));

            Sheet blatt = mappe.createSheet("Auswertung");
            text(blatt.createRow(0), 0, a.status().getBezeichnung() + " " + a.gruppe().getBezeichnung(), titel);
            text(blatt.createRow(1), 0, "Zeitraum " + DATUM.format(a.von()) + " – " + DATUM.format(a.bis())
                    + " · erstellt am " + ZEITPUNKT.format(LocalDateTime.now()) + " Uhr", text);
            text(blatt.createRow(2), 0, "Gezählt wird jede Reservierung mit mindestens einem Miettag im Zeitraum; "
                    + "Miettage" + (a.mitUmsatz() ? " und Umsatz (netto)" : "") + " nur für die Tage im Zeitraum."
                    + (a.gruppe().istZeitlich() ? " Über einen Monatswechsel zählt eine Reservierung in beiden Zeilen, "
                            + "in der Summe einmal." : ""), text);

            String[] spalten = a.mitUmsatz()
                    ? new String[] { a.gruppe().getSpalte(), "Reservierungen", "Miettage", "Umsatz netto" }
                    : new String[] { a.gruppe().getSpalte(), "Reservierungen", "Miettage" };
            int[] breiten = { 42, 16, 12, 16 };
            Row kopfzeile = blatt.createRow(KOPFZEILE);
            for (int i = 0; i < spalten.length; i++) {
                text(kopfzeile, i, spalten[i], kopf);
                blatt.setColumnWidth(i, breiten[i] * 256);
            }
            blatt.createFreezePane(0, KOPFZEILE + 1);

            int zeile = KOPFZEILE + 1;
            for (Zeile z : a.zeilen()) {
                schreibe(blatt.createRow(zeile++), z, a.mitUmsatz(), text, zahl, euro);
            }
            int letzteDaten = zeile - 1;
            if (a.gruppe() != AuswertungService.Gruppe.GESAMT) {
                schreibe(blatt.createRow(zeile), a.summe(), a.mitUmsatz(), summeText, summeZahl, summeEuro);
            }
            blatt.setAutoFilter(new CellRangeAddress(KOPFZEILE, Math.max(letzteDaten, KOPFZEILE), 0, spalten.length - 1));
            mappe.write(aus);
            return aus.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Excel-Datei konnte nicht erzeugt werden", e);
        }
    }

    private static void schreibe(Row r, Zeile z, boolean mitUmsatz, CellStyle text, CellStyle zahl, CellStyle euro) {
        text(r, 0, z.bezeichnung(), text);
        zahl(r, 1, z.anzahl(), zahl);
        zahl(r, 2, z.miettage(), zahl);
        if (mitUmsatz) {
            Cell c = r.createCell(3);
            c.setCellValue(z.umsatz().doubleValue());
            c.setCellStyle(euro);
        }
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
}
