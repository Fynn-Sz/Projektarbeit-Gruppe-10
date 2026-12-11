package de.projektarbeit.maschinenverleih.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;

/**
 * Abrechnung fuer einen Zeitraum (z. B. einen Monat) - fuer Buchhaltung und Administrator.
 * <p>
 * Regeln:
 * <ul>
 *   <li>Abgerechnet wird nach Leistungszeitraum: Eine Reservierung vom 28.11. bis 03.12. zaehlt im November mit
 *       3 Tagen und im Dezember mit 3 Tagen. So wird kein Tag doppelt oder gar nicht abgerechnet.</li>
 *   <li>Preis = Miettage im Zeitraum x vereinbarter Tagesmietpreis (Preis-Snapshot der Reservierung, nicht der
 *       heutige Preis der Maschine). Preise sind netto; dazu kommen 19 % MwSt.</li>
 *   <li>Nur bestaetigte Reservierungen werden abgerechnet. Stornierte stehen gesondert in der Liste
 *       "Stornierungen" (Nachvollziehbarkeit), ohne Betrag.</li>
 * </ul>
 * Zusaetzlich zur URL-Regel /abrechnung/** ist der Service selbst geschuetzt (@PreAuthorize).
 */
@Service
@PreAuthorize("hasAuthority('ABRECHNUNG_EXPORTIEREN')")
public class AbrechnungService {

    /** Regelsteuersatz in Deutschland (§ 12 Abs. 1 UStG). */
    public static final BigDecimal MWST_SATZ = new BigDecimal("0.19");

    /** Laengster Zeitraum fuer eine Abrechnung - ein Jahr (Schaltjahr) reicht fuer jeden Jahresabschluss. */
    public static final int MAX_TAGE = 366;

    private static final String TABELLE = "abrechnung";

    /** Eine abgerechnete Reservierung (nur der Teil im Zeitraum). */
    public record Position(Long reservierungId, String kundennummer, String kunde, String kundentyp,
            String inventarnummer, String maschine, LocalDate von, LocalDate bis, long tageImZeitraum,
            BigDecimal tagesmietpreis, BigDecimal netto, BigDecimal mwst, BigDecimal brutto) {
    }

    /** Was ein Kunde im Zeitraum insgesamt zu zahlen hat - Grundlage fuer die Rechnung. */
    public record KundenSumme(String kundennummer, String kunde, int anzahl, long tage, BigDecimal netto,
            BigDecimal mwst, BigDecimal brutto) {
    }

    /** Auslastung einer Maschine: vermietete Tage im Verhaeltnis zu den Tagen des Zeitraums. */
    public record Auslastung(String inventarnummer, String maschine, long vermieteteTage, BigDecimal prozent,
            BigDecimal netto) {
    }

    /** Stornierte Reservierung im Zeitraum - wird nicht berechnet, aber aufgefuehrt. */
    public record Stornierung(Long reservierungId, String kundennummer, String kunde, String maschine,
            LocalDate von, LocalDate bis) {
    }

    public record Abrechnung(LocalDate von, LocalDate bis, long tage, List<Position> positionen,
            List<KundenSumme> kunden, List<Auslastung> maschinen, List<Stornierung> stornierungen,
            BigDecimal summeNetto, BigDecimal summeMwst, BigDecimal summeBrutto) {
    }

    private final ReservierungRepository reservierungRepository;
    private final MaschineRepository maschineRepository;
    private final AuditService auditService;
    private final AbrechnungExcel excel;

    public AbrechnungService(ReservierungRepository reservierungRepository, MaschineRepository maschineRepository,
            AuditService auditService, AbrechnungExcel excel) {
        this.reservierungRepository = reservierungRepository;
        this.maschineRepository = maschineRepository;
        this.auditService = auditService;
        this.excel = excel;
    }

    /** Abrechnung berechnen (Vorschau auf der Seite) - aendert nichts, wird nicht protokolliert. */
    @Transactional(readOnly = true)
    public Abrechnung erstelle(LocalDate von, LocalDate bis) {
        pruefeZeitraum(von, bis);
        long tageGesamt = ChronoUnit.DAYS.between(von, bis) + 1;

        List<Position> positionen = new ArrayList<>();
        List<Stornierung> stornierungen = new ArrayList<>();
        for (Reservierung r : reservierungRepository.imZeitraum(von, bis)) {
            var kunde = r.getKunde();
            var maschine = r.getMaschine();
            if (r.getStatus() == ReservierungsStatus.STORNIERT) {
                stornierungen.add(new Stornierung(r.getId(), kunde.getKundennummer(), kunde.getAnzeigename(),
                        maschine.getBezeichnung(), r.getVon(), r.getBis()));
                continue;
            }
            if (r.getStatus() != ReservierungsStatus.BESTAETIGT) {
                continue; // nur verbindliche Reservierungen werden berechnet
            }
            long tage = tageImZeitraum(r.getVon(), r.getBis(), von, bis);
            BigDecimal netto = r.getTagesmietpreis().multiply(BigDecimal.valueOf(tage)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal mwst = mwst(netto);
            positionen.add(new Position(r.getId(), kunde.getKundennummer(), kunde.getAnzeigename(),
                    kunde.getKundentyp() == null ? "" : kunde.getKundentyp().getBezeichnung(),
                    maschine.getInventarnummer(), maschine.getBezeichnung(), r.getVon(), r.getBis(), tage,
                    r.getTagesmietpreis(), netto, mwst, netto.add(mwst)));
        }

        return new Abrechnung(von, bis, tageGesamt, List.copyOf(positionen), summenJeKunde(positionen),
                auslastung(positionen, tageGesamt), List.copyOf(stornierungen),
                summe(positionen, Position::netto), summe(positionen, Position::mwst), summe(positionen, Position::brutto));
    }

    /**
     * Abrechnung als Excel-Datei (.xlsx). Jeder Export wird im Audit-Log protokolliert: wer, wann, welcher
     * Zeitraum - die Datei enthaelt Kundendaten und Umsaetze (DSGVO: Nachvollziehbarkeit der Weitergabe).
     */
    @Transactional
    public byte[] exportiere(LocalDate von, LocalDate bis) {
        Abrechnung abrechnung = erstelle(von, bis);
        byte[] datei = excel.erzeuge(abrechnung);
        auditService.protokolliere(AuditAktion.EXPORTIERT, TABELLE, null, null,
                "Abrechnung " + von + " bis " + bis + ": " + abrechnung.positionen().size() + " Positionen, "
                        + abrechnung.summeNetto() + " EUR netto");
        return datei;
    }

    /** Dateiname fuer den Download, z. B. "Abrechnung_2026-11-01_bis_2026-11-30.xlsx". */
    public static String dateiname(LocalDate von, LocalDate bis) {
        return "Abrechnung_" + von + "_bis_" + bis + ".xlsx";
    }

    static void pruefeZeitraum(LocalDate von, LocalDate bis) {
        if (von == null || bis == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte Start- und Enddatum angeben.");
        }
        if (bis.isBefore(von)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Das Enddatum darf nicht vor dem Startdatum liegen.");
        }
        if (ChronoUnit.DAYS.between(von, bis) + 1 > MAX_TAGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Der Zeitraum darf höchstens " + MAX_TAGE + " Tage lang sein.");
        }
    }

    /** Miettage der Reservierung, die in den Abrechnungszeitraum fallen (von und bis zaehlen jeweils mit). */
    static long tageImZeitraum(LocalDate reservierungVon, LocalDate reservierungBis, LocalDate von, LocalDate bis) {
        LocalDate start = reservierungVon.isAfter(von) ? reservierungVon : von;
        LocalDate ende = reservierungBis.isBefore(bis) ? reservierungBis : bis;
        return ende.isBefore(start) ? 0 : ChronoUnit.DAYS.between(start, ende) + 1;
    }

    static BigDecimal mwst(BigDecimal netto) {
        return netto.multiply(MWST_SATZ).setScale(2, RoundingMode.HALF_UP);
    }

    private static List<KundenSumme> summenJeKunde(List<Position> positionen) {
        Map<String, List<Position>> jeKunde = new LinkedHashMap<>();
        positionen.forEach(p -> jeKunde.computeIfAbsent(p.kundennummer(), k -> new ArrayList<>()).add(p));
        return jeKunde.values().stream()
                .map(liste -> new KundenSumme(liste.getFirst().kundennummer(), liste.getFirst().kunde(), liste.size(),
                        liste.stream().mapToLong(Position::tageImZeitraum).sum(), summe(liste, Position::netto),
                        summe(liste, Position::mwst), summe(liste, Position::brutto)))
                .sorted(Comparator.comparing(KundenSumme::netto).reversed().thenComparing(KundenSumme::kundennummer))
                .toList();
    }

    /** Alle Maschinen, auch ungenutzte (0 %) - gerade die sind fuer die Buchhaltung interessant. */
    private List<Auslastung> auslastung(List<Position> positionen, long tageGesamt) {
        Map<String, List<Position>> jeMaschine = new LinkedHashMap<>();
        positionen.forEach(p -> jeMaschine.computeIfAbsent(p.inventarnummer(), k -> new ArrayList<>()).add(p));
        return maschineRepository.findAll(Sort.by("inventarnummer")).stream()
                .map(m -> {
                    var liste = jeMaschine.getOrDefault(m.getInventarnummer(), List.of());
                    long tage = liste.stream().mapToLong(Position::tageImZeitraum).sum();
                    BigDecimal prozent = BigDecimal.valueOf(tage * 100)
                            .divide(BigDecimal.valueOf(tageGesamt), 1, RoundingMode.HALF_UP);
                    return new Auslastung(m.getInventarnummer(), m.getBezeichnung(), tage, prozent,
                            summe(liste, Position::netto));
                })
                .sorted(Comparator.comparing(Auslastung::prozent).reversed().thenComparing(Auslastung::inventarnummer))
                .toList();
    }

    private static BigDecimal summe(List<Position> positionen, Function<Position, BigDecimal> wert) {
        return positionen.stream().map(wert).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }
}
