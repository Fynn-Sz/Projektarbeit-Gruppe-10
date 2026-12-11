package de.projektarbeit.maschinenverleih.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.stream.IntStream;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.KundeResponse;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;

/**
 * Abrechnungsexport und Preis-Snapshot mit echter Datenbank. Jeder Test wird zurueckgerollt.
 * <p>
 * Testfall (November eines Jahres weit in der Zukunft, 30 Tage), Maschine anfangs 40 EUR/Tag:
 * <pre>
 *  R1 Kunde A  29.10. - 03.11.  40 EUR   -> im November 3 Tage = 120,00
 *  R2 Kunde A  10.11. - 14.11.  40 EUR   -> 5 Tage             = 200,00
 *  -- Preis der Maschine wird auf 80 EUR erhoeht --
 *  R3 Kunde B  28.11. - 02.12.  80 EUR   -> im November 3 Tage = 240,00
 *  R4 Kunde B  20.11. - 21.11.  storniert -> nicht berechnet, unter "Stornierungen"
 *  Summe netto 560,00 · MwSt 106,40 · brutto 666,40 · Auslastung 11 von 30 Tagen = 36,7 %
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "test-abrechnung", authorities = "ABRECHNUNG_EXPORTIEREN")
class AbrechnungIntegrationTest {

    private static final YearMonth MONAT = YearMonth.of(LocalDate.now().getYear() + 8, 11);
    private static final LocalDate VON = MONAT.atDay(1);
    private static final LocalDate BIS = MONAT.atEndOfMonth();

    // Kunde mit einem "Firmennamen", der in Excel eine Formel waere - darf nie als Formel in der Datei landen
    private static final String FORMEL_FIRMA = "=HYPERLINK(\"http://example.invalid\",\"klick\")";

    @Autowired
    private AbrechnungService service;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private KundeService kundeService;

    @Autowired
    private MaschineService maschineService;

    @Autowired
    private KategorieService kategorieService;

    @Autowired
    private StandortService standortService;

    @Autowired
    private ReservierungService reservierungService;

    @Autowired
    private JdbcTemplate jdbc;

    private KundeResponse kundeA;
    private KundeResponse kundeB;
    private String inventarnummer;
    private ReservierungResponse r1;
    private ReservierungResponse r3;
    private ReservierungResponse r4;

    @BeforeEach
    void testdatenAnlegen() {
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        kundeA = kundeService.anlegen(new KundeRequest("ABA-" + kennung, Kundentyp.GEWERBE, FORMEL_FIRMA, null, "Anton",
                "Abrechnung", "a-" + kennung + "@abrechnungstest.example", null, "Teststr. 1", "33602", "Bielefeld",
                null, null, null));
        kundeB = kundeService.anlegen(new KundeRequest("ABB-" + kennung, Kundentyp.PRIVAT, null, null, "Berta",
                "Abrechnung", "b-" + kennung + "@abrechnungstest.example", null, "Teststr. 2", "33602", "Bielefeld",
                null, null, null));
        inventarnummer = "AB-" + kennung;
        var maschine = maschineService.anlegen(maschine(new BigDecimal("40.00")));

        r1 = reservieren(kundeA, maschine.id(), VON.minusDays(3), VON.plusDays(2));   // 29.10. - 03.11.
        reservieren(kundeA, maschine.id(), VON.plusDays(9), VON.plusDays(13));        // 10.11. - 14.11.

        // Preiserhoehung: gilt nur fuer NEUE Reservierungen
        maschineService.aendern(maschine.id(), maschine(new BigDecimal("80.00")));

        r3 = reservieren(kundeB, maschine.id(), VON.plusDays(27), VON.plusDays(31));  // 28.11. - 02.12.
        r4 = reservieren(kundeB, maschine.id(), VON.plusDays(19), VON.plusDays(20));  // 20.11. - 21.11.
        reservierungService.stornieren(r4.id());
    }

    private MaschineRequest maschine(BigDecimal preis) {
        return new MaschineRequest(inventarnummer, "Abrechnungstest-Walze", kategorieService.alle().getFirst().id(),
                standortService.alle().getFirst().id(), "Testwerk", 2021, 10, 500, preis, null, MaschinenStatus.VERFUEGBAR);
    }

    private ReservierungResponse reservieren(KundeResponse kunde, Long maschineId, LocalDate von, LocalDate bis) {
        return reservierungService.reservieren(new ReservierungRequest(kunde.id(), maschineId, von, bis));
    }

    private static RequestPostProcessor buchhaltung() {
        return user("test-abrechnung").authorities(() -> "ABRECHNUNG_EXPORTIEREN");
    }

    // ---------- Preis-Snapshot ----------

    @Test
    void preiserhoehungAendertBestehendeReservierungenNicht() {
        var alt = reservierungService.finde(r1.id());
        assertThat(alt.tagesmietpreis()).isEqualByComparingTo("40.00");
        assertThat(alt.voraussichtlicherPreis()).isEqualByComparingTo("240.00"); // 6 Tage x 40
        assertThat(reservierungService.finde(r3.id()).tagesmietpreis()).isEqualByComparingTo("80.00");
    }

    // ---------- Berechnung ----------

    @Test
    void rechnetNachLeistungszeitraumMitVereinbartemPreis() {
        var a = service.erstelle(VON, BIS);

        assertThat(a.tage()).isEqualTo(30);
        assertThat(a.positionen()).extracting(AbrechnungService.Position::tageImZeitraum).containsExactly(3L, 5L, 3L);
        assertThat(a.positionen()).extracting(AbrechnungService.Position::netto)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("120.00"), new BigDecimal("200.00"), new BigDecimal("240.00"));
        assertThat(a.summeNetto()).isEqualByComparingTo("560.00");
        assertThat(a.summeMwst()).isEqualByComparingTo("106.40");
        assertThat(a.summeBrutto()).isEqualByComparingTo("666.40");
    }

    @Test
    void summenJeKundeMitHoechstemUmsatzZuerst() {
        var kunden = service.erstelle(VON, BIS).kunden();

        assertThat(kunden).extracting(AbrechnungService.KundenSumme::kundennummer)
                .containsExactly(kundeA.kundennummer(), kundeB.kundennummer());
        var a = kunden.getFirst();
        assertThat(a.anzahl()).isEqualTo(2);
        assertThat(a.tage()).isEqualTo(8);
        assertThat(a.netto()).isEqualByComparingTo("320.00");
        assertThat(a.brutto()).isEqualByComparingTo("380.80");
    }

    @Test
    void auslastungUndStornierungen() {
        var a = service.erstelle(VON, BIS);

        var walze = a.maschinen().stream().filter(m -> m.inventarnummer().equals(inventarnummer)).findFirst().orElseThrow();
        assertThat(walze.vermieteteTage()).isEqualTo(11);
        assertThat(walze.prozent()).isEqualByComparingTo("36.7");
        assertThat(walze.netto()).isEqualByComparingTo("560.00");

        assertThat(a.stornierungen()).singleElement()
                .satisfies(s -> assertThat(s.reservierungId()).isEqualTo(r4.id()));
        assertThat(a.positionen()).extracting(AbrechnungService.Position::reservierungId).doesNotContain(r4.id());
    }

    @Test
    void tageImZeitraumZaehltNurDieUeberschneidung() {
        LocalDate von = LocalDate.of(2030, 11, 1);
        LocalDate bis = LocalDate.of(2030, 11, 30);
        assertThat(AbrechnungService.tageImZeitraum(LocalDate.of(2030, 10, 29), LocalDate.of(2030, 11, 3), von, bis)).isEqualTo(3);
        assertThat(AbrechnungService.tageImZeitraum(LocalDate.of(2030, 11, 5), LocalDate.of(2030, 11, 5), von, bis)).isEqualTo(1);
        assertThat(AbrechnungService.tageImZeitraum(LocalDate.of(2030, 10, 1), LocalDate.of(2030, 12, 31), von, bis)).isEqualTo(30);
        assertThat(AbrechnungService.tageImZeitraum(LocalDate.of(2030, 12, 1), LocalDate.of(2030, 12, 3), von, bis)).isZero();
    }

    @Test
    void ungueltigeZeitraeumeWerdenAbgelehnt() {
        assertThatThrownBy(() -> service.erstelle(BIS, VON)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Enddatum darf nicht vor dem Startdatum");
        assertThatThrownBy(() -> service.erstelle(VON, VON.plusDays(AbrechnungService.MAX_TAGE)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("höchstens 366 Tage");
        assertThatThrownBy(() -> service.erstelle(null, BIS)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @WithMockUser(username = "test-sachbearbeitung", authorities = { "STAMMDATEN_LESEN", "RESERVIERUNGEN_ALLE_LESEN" })
    void serviceIstOhneBerechtigungGesperrtAuchOhneUmwegUeberDieAdresse() {
        assertThatThrownBy(() -> service.erstelle(VON, BIS)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.exportiere(VON, BIS)).isInstanceOf(AccessDeniedException.class);
    }

    // ---------- Weboberflaeche und Excel-Datei ----------

    @Test
    void seiteZeigtVorschauUndDownload() throws Exception {
        mvc.perform(get("/abrechnung").param("von", VON.toString()).param("bis", BIS.toString()).with(buchhaltung()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Als Excel herunterladen")))
                .andExpect(content().string(containsString("/abrechnung/export?von=" + VON + "&amp;bis=" + BIS)))
                .andExpect(content().string(containsString("560,00 €")))
                .andExpect(content().string(containsString("666,40 €")))
                .andExpect(content().string(containsString(kundeA.kundennummer())))
                .andExpect(content().string(containsString("36,7 %")));
    }

    @Test
    void seiteZeigtFehlerBeiUngueltigemZeitraum() throws Exception {
        mvc.perform(get("/abrechnung").param("von", BIS.toString()).param("bis", VON.toString()).with(buchhaltung()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Das Enddatum darf nicht vor dem Startdatum liegen.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Als Excel herunterladen"))));
    }

    @Test
    void exportLiefertExcelMitVierBlaetternFormelnUndAuditEintrag() throws Exception {
        byte[] datei = mvc.perform(get("/abrechnung/export").param("von", VON.toString()).param("bis", BIS.toString())
                        .with(buchhaltung()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        containsString("Abrechnung_" + VON + "_bis_" + BIS + ".xlsx")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var mappe = new XSSFWorkbook(new ByteArrayInputStream(datei))) {
            assertThat(IntStream.range(0, mappe.getNumberOfSheets()).mapToObj(mappe::getSheetName).toList())
                    .isEqualTo(AbrechnungExcel.BLAETTER);

            var positionen = mappe.getSheet("Positionen");
            var erste = positionen.getRow(4); // Zeile 0 Titel, 1 Zeitraum, 3 Spaltenkoepfe, ab 4 Daten
            assertThat((long) erste.getCell(0).getNumericCellValue()).isEqualTo(r1.id());
            // Formel-Injektion: der "Firmenname" bleibt Text
            assertThat(erste.getCell(2).getCellType()).isEqualTo(CellType.STRING);
            assertThat(erste.getCell(2).getStringCellValue()).startsWith(FORMEL_FIRMA);
            assertThat(erste.getCell(10).getNumericCellValue()).isEqualTo(120.0);
            // Summenzeile als echte Excel-Formel
            var summe = positionen.getRow(7);
            assertThat(summe.getCell(10).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(summe.getCell(10).getCellFormula()).isEqualTo("SUM(K5:K7)");

            var kunden = mappe.getSheet("Summen je Kunde");
            assertThat(kunden.getRow(4).getCell(0).getStringCellValue()).isEqualTo(kundeA.kundennummer());
            assertThat(kunden.getRow(4).getCell(4).getNumericCellValue()).isEqualTo(320.0);

            assertThat(mappe.getSheet("Stornierungen").getRow(4).getCell(0).getNumericCellValue())
                    .isEqualTo(r4.id().doubleValue());
        }

        // Wer hat wann welchen Zeitraum exportiert?
        assertThat(jdbc.queryForList("SELECT neue_werte FROM audit_log WHERE aktion = 'EXPORTIERT' AND benutzer = ?",
                String.class, "test-abrechnung"))
                .singleElement().asString().contains(VON.toString(), BIS.toString(), "3 Positionen", "560.00");
    }
}
