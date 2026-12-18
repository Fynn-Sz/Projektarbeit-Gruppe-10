package de.projektarbeit.maschinenverleih.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.KategorieRequest;
import de.projektarbeit.maschinenverleih.dto.KundeRequest;
import de.projektarbeit.maschinenverleih.dto.MaschineRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.StandortRequest;
import de.projektarbeit.maschinenverleih.model.Kundentyp;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Auswertung;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Gruppe;
import de.projektarbeit.maschinenverleih.service.AuswertungService.StatusFilter;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Zeile;

/**
 * Auswertungen des Hilfe-Assistenten mit echter Datenbank; jeder Test wird zurueckgerollt.
 * <p>
 * Testfall im 4. Quartal eines Jahres weit in der Zukunft (dort gibt es sonst keine Reservierungen):
 * <pre>
 *  R1 Kunde A  Maschine 1 (40 EUR)   30.09. - 02.10.  bestaetigt -> im Quartal 2 Tage (Oktober)      =  80,00
 *  R2 Kunde A  Maschine 1            30.10. - 02.11.  bestaetigt -> 2 Tage Oktober + 2 Tage November = 160,00
 *  R3 Kunde B  Maschine 2 (100 EUR)  10.11. - 12.11.  angefragt
 *  R4 Kunde B  Maschine 2            20.11. - 21.11.  storniert
 *  Bestaetigt: 2 Reservierungen, 6 Miettage, 240,00 EUR netto - genau die Summe der Abrechnung.
 *  Dezember: keine Reservierung - die Zeile erscheint trotzdem (mit 0).
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "test-auswertung", authorities = { "RESERVIERUNGEN_ALLE_LESEN", "ABRECHNUNG_EXPORTIEREN" })
class AuswertungIntegrationTest {

    private static final int JAHR = LocalDate.now().getYear() + 9;
    private static final LocalDate VON = LocalDate.of(JAHR, 10, 1);
    private static final LocalDate BIS = LocalDate.of(JAHR, 12, 31);

    // Firmenname, der in Excel eine Formel waere - darf nie als Formel in der Datei landen
    private static final String FORMEL_FIRMA = "=HYPERLINK(\"http://example.invalid\",\"klick\")";

    @Autowired
    private AuswertungService service;

    @Autowired
    private AbrechnungService abrechnungService;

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

    private String kategorie;
    private String standort1;
    private String standort2;
    private String kundeA;

    @BeforeEach
    void testdatenAnlegen() {
        String kennung = UUID.randomUUID().toString().substring(0, 8);
        kategorie = "Auswertungskategorie " + kennung;
        Long kategorieId = kategorieService.anlegen(new KategorieRequest(kategorie)).id();
        standort1 = "Auswertungsort A " + kennung;
        standort2 = "Auswertungsort B " + kennung;
        Long ort1 = standortService.anlegen(new StandortRequest(standort1, "Testweg 1", "33602", "Bielefeld")).id();
        Long ort2 = standortService.anlegen(new StandortRequest(standort2, "Testweg 2", "33602", "Bielefeld")).id();
        Long maschine1 = maschine("AW1-" + kennung, kategorieId, ort1, "40.00");
        Long maschine2 = maschine("AW2-" + kennung, kategorieId, ort2, "100.00");

        Long a = kundeService.anlegen(new KundeRequest("AWA-" + kennung, Kundentyp.GEWERBE, FORMEL_FIRMA, null, "Anna",
                "Auswertung", "a-" + kennung + "@auswertungstest.example", null, "Teststr. 1", "33602", "Bielefeld",
                null, null, null)).id();
        Long b = kundeService.anlegen(new KundeRequest("AWB-" + kennung, Kundentyp.PRIVAT, null, null, "Bernd",
                "Auswertung", "b-" + kennung + "@auswertungstest.example", null, "Teststr. 2", "33602", "Bielefeld",
                null, null, null)).id();
        kundeA = kundeService.lade(a).getAnzeigename() + " (AWA-" + kennung + ")";

        reservierungService.reservieren(new ReservierungRequest(a, maschine1, VON.minusDays(1), VON.plusDays(1)));
        reservierungService.reservieren(new ReservierungRequest(a, maschine1, LocalDate.of(JAHR, 10, 30),
                LocalDate.of(JAHR, 11, 2)));
        reservierungService.anfragen(new ReservierungRequest(b, maschine2, LocalDate.of(JAHR, 11, 10),
                LocalDate.of(JAHR, 11, 12)));
        var storniert = reservierungService.reservieren(new ReservierungRequest(b, maschine2, LocalDate.of(JAHR, 11, 20),
                LocalDate.of(JAHR, 11, 21)));
        reservierungService.stornieren(storniert.id());
    }

    @AfterTransaction
    void auditAufraeumen() {
        // Verweigerte Zugriffe speichert die Anwendung sofort (eigene Transaktion) - nicht zurueckgerollt
        jdbc.update("DELETE FROM audit_log WHERE benutzer LIKE 'test-auswertung%'");
    }

    private Long maschine(String inventarnummer, Long kategorieId, Long standortId, String preis) {
        return maschineService.anlegen(new MaschineRequest(inventarnummer, "Auswertungsmaschine " + inventarnummer,
                kategorieId, standortId, "Testwerk", 2022, 10, 500, new BigDecimal(preis), null,
                MaschinenStatus.VERFUEGBAR)).id();
    }

    // ---------- Berechnung ----------

    @Test
    void proMonatMitLeeremMonatUndMonatswechsel() {
        Auswertung a = service.erstelle(VON, BIS, Gruppe.MONAT, StatusFilter.BESTAETIGT);

        assertThat(a.mitUmsatz()).isTrue();
        assertThat(a.zeilen()).extracting(Zeile::bezeichnung)
                .containsExactly("Oktober " + JAHR, "November " + JAHR, "Dezember " + JAHR);
        assertZeile(a.zeilen().get(0), 2, 4, "160.00");
        assertZeile(a.zeilen().get(1), 1, 2, "80.00");
        assertZeile(a.zeilen().get(2), 0, 0, "0.00");
        // R2 steht im Oktober und im November, in der Summe aber nur einmal
        assertThat(a.summe().bezeichnung()).isEqualTo("Summe");
        assertZeile(a.summe(), 2, 6, "240.00");
    }

    @Test
    void umsatzStimmtMitDerAbrechnungUeberein() {
        var abrechnung = abrechnungService.erstelle(VON, BIS);
        Auswertung a = service.erstelle(VON, BIS, Gruppe.GESAMT, StatusFilter.BESTAETIGT);

        assertThat(a.zeilen()).hasSize(1);
        assertThat(a.zeilen().getFirst()).isEqualTo(a.summe());
        assertThat(a.summe().bezeichnung()).isEqualTo("Gesamt");
        assertThat(a.summe().umsatz()).isEqualByComparingTo(abrechnung.summeNetto());
    }

    @Test
    void quartaleWerdenAufDenZeitraumZugeschnitten() {
        Auswertung a = service.erstelle(LocalDate.of(JAHR, 9, 15), BIS, Gruppe.QUARTAL, StatusFilter.BESTAETIGT);

        assertThat(a.zeilen()).extracting(Zeile::bezeichnung).containsExactly("Q3 " + JAHR, "Q4 " + JAHR);
        assertZeile(a.zeilen().get(0), 1, 1, "40.00");   // nur der 30.09.
        assertZeile(a.zeilen().get(1), 2, 6, "240.00");
        assertZeile(a.summe(), 2, 7, "280.00");
    }

    @Test
    void nachMerkmalNurMitDatenUndDieMeistenMiettageZuerst() {
        Auswertung a = service.erstelle(VON, BIS, Gruppe.STANDORT, StatusFilter.ALLE);

        // Bei "jeder Status" gibt es keinen Umsatz - angefragt und storniert ist kein Umsatz
        assertThat(a.mitUmsatz()).isFalse();
        assertThat(a.zeilen()).containsExactly(new Zeile(standort1, 2, 6, null), new Zeile(standort2, 2, 5, null));
        assertThat(a.summe()).isEqualTo(new Zeile("Summe", 4, 11, null));

        assertThat(service.erstelle(VON, BIS, Gruppe.KATEGORIE, StatusFilter.BESTAETIGT).zeilen())
                .containsExactly(new Zeile(kategorie, 2, 6, new BigDecimal("240.00")));
        assertThat(service.erstelle(VON, BIS, Gruppe.KUNDE, StatusFilter.BESTAETIGT).zeilen())
                .extracting(Zeile::bezeichnung).containsExactly(kundeA);
        assertThat(service.erstelle(VON, BIS, Gruppe.MASCHINE, StatusFilter.STORNIERT).zeilen())
                .extracting(Zeile::anzahl, Zeile::miettage).containsExactly(org.assertj.core.groups.Tuple.tuple(1L, 2L));
        assertThat(service.erstelle(VON, BIS, Gruppe.GESAMT, StatusFilter.ANGEFRAGT).summe())
                .isEqualTo(new Zeile("Gesamt", 1, 3, null));
    }

    @Test
    @WithMockUser(username = "test-auswertung-sb", authorities = "RESERVIERUNGEN_ALLE_LESEN")
    void ohneAbrechnungsrechtKeinUmsatz() {
        Auswertung a = service.erstelle(VON, BIS, Gruppe.MONAT, StatusFilter.BESTAETIGT);

        assertThat(a.mitUmsatz()).isFalse();
        assertThat(a.zeilen()).allSatisfy(z -> assertThat(z.umsatz()).isNull());
        assertThat(a.summe()).isEqualTo(new Zeile("Summe", 2, 6, null));
    }

    @Test
    @WithMockUser(username = "test-auswertung-kunde", authorities = "RESERVIERUNGEN_EIGENE")
    void kundenDuerfenKeineAuswertung() {
        assertThatThrownBy(() -> service.erstelle(VON, BIS, Gruppe.MONAT, StatusFilter.BESTAETIGT))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void zeitraumWirdGeprueft() {
        assertThatThrownBy(() -> service.erstelle(BIS, VON, Gruppe.MONAT, StatusFilter.BESTAETIGT))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Das Enddatum darf nicht vor dem Startdatum liegen.");
        assertThatThrownBy(() -> service.erstelle(VON, VON.plusDays(366), Gruppe.MONAT, StatusFilter.BESTAETIGT))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("höchstens 366 Tage");
    }

    // ---------- Excel-Download ----------

    @Test
    void excelMitUmsatzUndAuditEintrag() throws Exception {
        byte[] datei = mvc.perform(get("/auswertung/export").with(mitarbeiter("test-auswertung-bh",
                        "RESERVIERUNGEN_ALLE_LESEN", "ABRECHNUNG_EXPORTIEREN"))
                        .param("von", VON.toString()).param("bis", BIS.toString()).param("gruppe", "MONAT"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition",
                        containsString("Auswertung_" + VON + "_bis_" + BIS + "_pro_Monat.xlsx")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var mappe = new XSSFWorkbook(new ByteArrayInputStream(datei))) {
            var blatt = mappe.getSheet("Auswertung");
            assertThat(blatt.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Bestätigte Reservierungen pro Monat");
            assertThat(werte(blatt.getRow(4))).containsExactly("Monat", "Reservierungen", "Miettage", "Umsatz netto");
            assertThat(blatt.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Oktober " + JAHR);
            assertThat(blatt.getRow(5).getCell(1).getNumericCellValue()).isEqualTo(2);
            assertThat(blatt.getRow(5).getCell(3).getNumericCellValue()).isEqualTo(160.0);
            assertThat(blatt.getRow(7).getCell(1).getNumericCellValue()).isZero();
            var summe = blatt.getRow(8);
            assertThat(summe.getCell(0).getStringCellValue()).isEqualTo("Summe");
            assertThat(summe.getCell(2).getNumericCellValue()).isEqualTo(6);
            assertThat(summe.getCell(3).getNumericCellValue()).isEqualTo(240.0);
            // Werte, keine Formeln
            assertThat(summe.getCell(3).getCellType()).isEqualTo(CellType.NUMERIC);
        }
        String eintrag = jdbc.queryForObject("SELECT neue_werte FROM audit_log WHERE benutzer = 'test-auswertung-bh' "
                + "AND tabelle = 'auswertung' AND aktion = 'EXPORTIERT'", String.class);
        assertThat(eintrag).contains(VON + " bis " + BIS, "pro Monat", "3 Zeilen", "mit Umsatz");
    }

    @Test
    void excelOhneUmsatzFuerSachbearbeitungUndKundennamenNieAlsFormel() throws Exception {
        byte[] datei = mvc.perform(get("/auswertung/export").with(mitarbeiter("test-auswertung-sb",
                        "RESERVIERUNGEN_ALLE_LESEN"))
                        .param("von", VON.toString()).param("bis", BIS.toString()).param("gruppe", "KUNDE"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        try (var mappe = new XSSFWorkbook(new ByteArrayInputStream(datei))) {
            var blatt = mappe.getSheet("Auswertung");
            assertThat(werte(blatt.getRow(4))).containsExactly("Kunde", "Reservierungen", "Miettage");
            var zelle = blatt.getRow(5).getCell(0);
            assertThat(zelle.getCellType()).isEqualTo(CellType.STRING);
            assertThat(zelle.getStringCellValue()).isEqualTo(kundeA);
        }
    }

    @Test
    void excelNurFuerMitarbeiterMitLeserecht() throws Exception {
        mvc.perform(get("/auswertung/export").with(mitarbeiter("test-auswertung-kunde", "RESERVIERUNGEN_EIGENE"))
                        .param("von", VON.toString()).param("bis", BIS.toString()).param("gruppe", "MONAT"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/auswertung/export").with(mitarbeiter("test-auswertung-stamm", "STAMMDATEN_LESEN"))
                        .param("von", VON.toString()).param("bis", BIS.toString()).param("gruppe", "MONAT"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/auswertung/export").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.anonymous())
                        .param("von", VON.toString()).param("bis", BIS.toString()).param("gruppe", "MONAT"))
                .andExpect(redirectedUrl("/anmelden"));
        Integer exporte = jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE tabelle = 'auswertung' "
                + "AND aktion = 'EXPORTIERT' AND benutzer LIKE 'test-auswertung%'", Integer.class);
        assertThat(exporte).isZero();
        Integer verweigert = jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE tabelle = 'auswertung' "
                + "AND aktion = 'ZUGRIFF_VERWEIGERT' AND benutzer LIKE 'test-auswertung%'", Integer.class);
        assertThat(verweigert).as("beide Ablehnungen protokolliert").isEqualTo(2);
    }

    @Test
    void ungueltigerZeitraumImDownload() throws Exception {
        mvc.perform(get("/auswertung/export").with(mitarbeiter("test-auswertung-bh", "RESERVIERUNGEN_ALLE_LESEN"))
                        .param("von", BIS.toString()).param("bis", VON.toString()).param("gruppe", "MONAT"))
                .andExpect(status().isBadRequest());
    }

    // ---------- Hilfen ----------

    private static void assertZeile(Zeile z, long anzahl, long miettage, String umsatz) {
        assertThat(z.anzahl()).as("Reservierungen in " + z.bezeichnung()).isEqualTo(anzahl);
        assertThat(z.miettage()).as("Miettage in " + z.bezeichnung()).isEqualTo(miettage);
        assertThat(z.umsatz()).as("Umsatz in " + z.bezeichnung()).isEqualByComparingTo(umsatz);
    }

    private static java.util.List<String> werte(Row zeile) {
        var werte = new java.util.ArrayList<String>();
        zeile.forEach(c -> werte.add(c.getStringCellValue()));
        return werte;
    }

    private static RequestPostProcessor mitarbeiter(String name, String... rechte) {
        return user(name).authorities(java.util.Arrays.stream(rechte)
                .map(r -> (org.springframework.security.core.GrantedAuthority) () -> r).toList());
    }
}
