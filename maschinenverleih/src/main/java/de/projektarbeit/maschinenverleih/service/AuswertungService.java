package de.projektarbeit.maschinenverleih.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;
import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;

/**
 * Auswertung der Reservierungen eines Zeitraums fuer Mitarbeiter - z. B. "Buchungen 2026 pro Monat" im
 * Hilfe-Assistenten, auch als Excel-Datei.
 * <p>
 * Regeln (wie in der Abrechnung):
 * <ul>
 *   <li>Gezaehlt wird jede Reservierung mit mindestens einem Miettag im Zeitraum. Miettage und Umsatz zaehlen nur
 *       die Tage im Zeitraum (Leistungszeitraum) - eine Reservierung vom 28.11. bis 03.12. zaehlt im November
 *       3 und im Dezember 3 Tage. Bei Monaten und Quartalen zaehlt eine solche Reservierung in beiden Zeilen,
 *       in der Summe aber nur einmal.</li>
 *   <li>Umsatz = Miettage x vereinbarter Tagesmietpreis, netto - nur fuer bestaetigte Reservierungen und nur mit
 *       der Berechtigung ABRECHNUNG_EXPORTIEREN (Buchhaltung, Administrator). Die Summe stimmt mit der Abrechnung
 *       desselben Zeitraums ueberein.</li>
 * </ul>
 * Geschuetzt wie die Liste aller Reservierungen (RESERVIERUNGEN_ALLE_LESEN); der Umsatz wird zusaetzlich hier
 * geprueft - nicht nur im Chat oder im HTML.
 */
@Service
@PreAuthorize("hasAuthority('RESERVIERUNGEN_ALLE_LESEN')")
public class AuswertungService {

    /** Laengster Zeitraum - wie die Abrechnung ein Jahr. */
    public static final int MAX_TAGE = AbrechnungService.MAX_TAGE;

    private static final String TABELLE = "auswertung";
    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMAN);

    /** Wonach die Zeilen gegliedert werden. */
    public enum Gruppe {
        MONAT("Monat", "pro Monat"),
        QUARTAL("Quartal", "pro Quartal"),
        KATEGORIE("Kategorie", "pro Kategorie"),
        STANDORT("Standort", "pro Standort"),
        MASCHINE("Maschine", "pro Maschine"),
        KUNDE("Kunde", "pro Kunde"),
        GESAMT("Zeitraum", "insgesamt");

        private final String spalte;
        private final String bezeichnung;

        Gruppe(String spalte, String bezeichnung) {
            this.spalte = spalte;
            this.bezeichnung = bezeichnung;
        }

        /** Kopf der ersten Spalte, z. B. "Monat". */
        public String getSpalte() {
            return spalte;
        }

        /** z. B. "pro Monat" */
        public String getBezeichnung() {
            return bezeichnung;
        }

        public boolean istZeitlich() {
            return this == MONAT || this == QUARTAL;
        }
    }

    /** Welche Reservierungen gezaehlt werden. */
    public enum StatusFilter {
        BESTAETIGT("Bestätigte Reservierungen", ReservierungsStatus.BESTAETIGT),
        ANGEFRAGT("Offene Anfragen", ReservierungsStatus.ANGEFRAGT),
        ABGELEHNT("Abgelehnte Anfragen", ReservierungsStatus.ABGELEHNT),
        STORNIERT("Stornierte Reservierungen", ReservierungsStatus.STORNIERT),
        ALLE("Alle Reservierungen (jeder Status)", null);

        private final String bezeichnung;
        private final ReservierungsStatus status;

        StatusFilter(String bezeichnung, ReservierungsStatus status) {
            this.bezeichnung = bezeichnung;
            this.status = status;
        }

        public String getBezeichnung() {
            return bezeichnung;
        }

        boolean passt(Reservierung r) {
            return status == null || r.getStatus() == status;
        }
    }

    /** Eine Zeile; {@code umsatz} ist {@code null}, wenn er nicht angezeigt wird. */
    public record Zeile(String bezeichnung, long anzahl, long miettage, BigDecimal umsatz) {
    }

    /**
     * @param summe     Summenzeile; jede Reservierung zaehlt dort einmal
     * @param mitUmsatz Umsatzspalte vorhanden (bestaetigte Reservierungen und Berechtigung ABRECHNUNG_EXPORTIEREN)
     */
    public record Auswertung(LocalDate von, LocalDate bis, Gruppe gruppe, StatusFilter status, List<Zeile> zeilen,
            Zeile summe, boolean mitUmsatz) {
    }

    private final ReservierungRepository repository;
    private final ZugriffsPruefung zugriff;
    private final AuditService auditService;
    private final AuswertungExcel excel;

    public AuswertungService(ReservierungRepository repository, ZugriffsPruefung zugriff, AuditService auditService,
            AuswertungExcel excel) {
        this.repository = repository;
        this.zugriff = zugriff;
        this.auditService = auditService;
        this.excel = excel;
    }

    /** Auswertung berechnen - aendert nichts, wird nicht protokolliert. */
    @Transactional(readOnly = true)
    public Auswertung erstelle(LocalDate von, LocalDate bis, Gruppe gruppe, StatusFilter status) {
        AbrechnungService.pruefeZeitraum(von, bis);
        boolean mitUmsatz = status == StatusFilter.BESTAETIGT && zugriff.hat(Berechtigung.ABRECHNUNG_EXPORTIEREN);
        List<Reservierung> reservierungen = repository.fuerAuswertung(von, bis).stream().filter(status::passt).toList();

        List<Zeile> zeilen = switch (gruppe) {
            case MONAT -> zeitlich(reservierungen, monate(von, bis), mitUmsatz);
            case QUARTAL -> zeitlich(reservierungen, quartale(von, bis), mitUmsatz);
            case KATEGORIE -> nachMerkmal(reservierungen, von, bis, r -> r.getMaschine().getKategorie().getName(), mitUmsatz);
            case STANDORT -> nachMerkmal(reservierungen, von, bis, r -> r.getMaschine().getStandort().getName(), mitUmsatz);
            case MASCHINE -> nachMerkmal(reservierungen, von, bis,
                    r -> r.getMaschine().getBezeichnung() + " (" + r.getMaschine().getInventarnummer() + ")", mitUmsatz);
            case KUNDE -> nachMerkmal(reservierungen, von, bis,
                    r -> r.getKunde().getAnzeigename() + " (" + r.getKunde().getKundennummer() + ")", mitUmsatz);
            case GESAMT -> List.of();
        };
        Zeile summe = zeile(gruppe == Gruppe.GESAMT ? "Gesamt" : "Summe", reservierungen, von, bis, mitUmsatz);
        if (gruppe == Gruppe.GESAMT) {
            zeilen = List.of(summe);
        }
        return new Auswertung(von, bis, gruppe, status, zeilen, summe, mitUmsatz);
    }

    /**
     * Auswertung als Excel-Datei. Jeder Export steht im Audit-Log (wer, wann, welcher Zeitraum) - die Datei kann
     * Kundennamen und Umsaetze enthalten.
     */
    @Transactional
    public byte[] exportiere(LocalDate von, LocalDate bis, Gruppe gruppe, StatusFilter status) {
        Auswertung auswertung = erstelle(von, bis, gruppe, status);
        byte[] datei = excel.erzeuge(auswertung);
        auditService.protokolliere(AuditAktion.EXPORTIERT, TABELLE, null, null,
                "Auswertung " + von + " bis " + bis + ", " + gruppe.getBezeichnung() + ", " + status.getBezeichnung()
                        + ": " + auswertung.zeilen().size() + " Zeilen" + (auswertung.mitUmsatz() ? ", mit Umsatz" : ""));
        return datei;
    }

    /** z. B. "Auswertung_2026-01-01_bis_2026-12-31_pro_Monat.xlsx" */
    public static String dateiname(LocalDate von, LocalDate bis, Gruppe gruppe) {
        return "Auswertung_" + von + "_bis_" + bis + "_" + gruppe.getBezeichnung().replace(' ', '_') + ".xlsx";
    }

    // ---------- Gliederung ----------

    /** Abschnitt eines zeitlichen Rasters (Monat, Quartal) - schon auf den Zeitraum zugeschnitten. */
    private record Abschnitt(String name, LocalDate von, LocalDate bis) {
    }

    private static List<Abschnitt> monate(LocalDate von, LocalDate bis) {
        var abschnitte = new ArrayList<Abschnitt>();
        for (YearMonth m = YearMonth.from(von); !m.isAfter(YearMonth.from(bis)); m = m.plusMonths(1)) {
            abschnitte.add(zugeschnitten(m.atDay(1).format(MONAT), m.atDay(1), m.atEndOfMonth(), von, bis));
        }
        return abschnitte;
    }

    private static List<Abschnitt> quartale(LocalDate von, LocalDate bis) {
        var abschnitte = new ArrayList<Abschnitt>();
        LocalDate start = LocalDate.of(von.getYear(), (von.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1, 1);
        for (LocalDate q = start; !q.isAfter(bis); q = q.plusMonths(3)) {
            abschnitte.add(zugeschnitten("Q" + q.get(IsoFields.QUARTER_OF_YEAR) + " " + q.getYear(), q,
                    q.plusMonths(3).minusDays(1), von, bis));
        }
        return abschnitte;
    }

    private static Abschnitt zugeschnitten(String name, LocalDate start, LocalDate ende, LocalDate von, LocalDate bis) {
        return new Abschnitt(name, start.isBefore(von) ? von : start, ende.isAfter(bis) ? bis : ende);
    }

    /** Alle Abschnitte, auch leere - eine Luecke im Jahr ist fuer eine Auswertung genauso aussagekraeftig. */
    private static List<Zeile> zeitlich(List<Reservierung> reservierungen, List<Abschnitt> abschnitte,
            boolean mitUmsatz) {
        return abschnitte.stream()
                .map(a -> zeile(a.name(), reservierungen, a.von(), a.bis(), mitUmsatz))
                .toList();
    }

    /** Nur Merkmale mit Reservierungen; die mit den meisten Miettagen zuerst. */
    private static List<Zeile> nachMerkmal(List<Reservierung> reservierungen, LocalDate von, LocalDate bis,
            Function<Reservierung, String> merkmal, boolean mitUmsatz) {
        Map<String, List<Reservierung>> gruppen = new LinkedHashMap<>();
        reservierungen.forEach(r -> gruppen.computeIfAbsent(merkmal.apply(r), k -> new ArrayList<>()).add(r));
        return gruppen.entrySet().stream()
                .map(e -> zeile(e.getKey(), e.getValue(), von, bis, mitUmsatz))
                .sorted(Comparator.comparingLong(Zeile::miettage).reversed().thenComparing(Zeile::bezeichnung))
                .toList();
    }

    /** Zeile fuer alle Reservierungen, die den Abschnitt beruehren (jede zaehlt einmal). */
    private static Zeile zeile(String name, List<Reservierung> reservierungen, LocalDate von, LocalDate bis,
            boolean mitUmsatz) {
        Set<Long> gezaehlt = new HashSet<>();
        long tage = 0;
        BigDecimal umsatz = BigDecimal.ZERO.setScale(2);
        for (Reservierung r : reservierungen) {
            long imAbschnitt = AbrechnungService.tageImZeitraum(r.getVon(), r.getBis(), von, bis);
            if (imAbschnitt > 0 && gezaehlt.add(r.getId())) {
                tage += imAbschnitt;
                umsatz = umsatz.add(r.getTagesmietpreis().multiply(BigDecimal.valueOf(imAbschnitt)));
            }
        }
        return new Zeile(name, gezaehlt.size(), tage, mitUmsatz ? umsatz.setScale(2, RoundingMode.HALF_UP) : null);
    }
}
