package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import de.projektarbeit.maschinenverleih.dto.MaschineResponse;
import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.MaschineService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Gefuehrte Suche nach freien Maschinen: Kategorie, Standort, Zeitraum - dann die Treffer mit Preis und Link zur
 * Reservierung. Dieselbe Suche wie auf der Seite "Suchen & Reservieren" ({@link MaschineService#verfuegbare}).
 * <p>
 * Der Handler merkt sich nichts: Jede Schaltflaeche schickt die bisherige Auswahl als Parameter mit
 * ({@value #KATEGORIE}, {@value #STANDORT}, {@value #VON}, {@value #BIS}; "alle" = ohne Filter). Die Parameter
 * kommen vom Browser und werden deshalb in jedem Schritt neu geprueft; Ungueltiges fuehrt zu einem Hinweis und
 * zur Frage nach dieser Angabe - nie zu einem Fehler.
 */
@Component
public class MaschinenSucheHandler implements ChatHandler {

    static final String KATEGORIE = "kategorie";
    static final String STANDORT = "standort";
    static final String VON = "von";
    static final String BIS = "bis";
    static final String ALLE = "alle";

    /** So viele Treffer zeigt der Chat als Karten; alle zeigt die Suchseite. */
    static final int MAX_KARTEN = 5;

    /** Im Chat nur Zeitraeume bis so weit in der Zukunft (weiter entfernte ueber die Suchseite). */
    static final int MAX_JAHRE_VORAUS = 2;

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TAG_MONAT = DateTimeFormatter.ofPattern("dd.MM.");

    private final MaschineService maschineService;
    private final KategorieService kategorieService;
    private final StandortService standortService;

    public MaschinenSucheHandler(MaschineService maschineService, KategorieService kategorieService,
            StandortService standortService) {
        this.maschineService = maschineService;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.MASCHINE_SUCHEN;
    }

    @Override
    public String bezeichnung() {
        return "Maschinensuche";
    }

    /** Wie die Seite "Suchen & Reservieren" (SecurityConfig): nicht fuer die Buchhaltung. */
    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_ALLE_BEARBEITEN, RESERVIERUNGEN_EIGENE);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        var hinweise = new ArrayList<Baustein>();
        Map<Long, String> kategorien = new LinkedHashMap<>();
        kategorieService.alle().forEach(k -> kategorien.put(k.id(), k.name()));
        Map<Long, String> standorte = new LinkedHashMap<>();
        standortService.alle().forEach(s -> standorte.put(s.id(), standortName(s.name(), s.ort())));

        Optional<Filter> kategorie = filter(kontext.parameter(KATEGORIE), kategorien, "alle Kategorien");
        Optional<Filter> standort = standorte.size() <= 1
                ? Optional.of(new Filter(null, "alle Standorte"))
                : filter(kontext.parameter(STANDORT), standorte, "alle Standorte");
        if (kontext.parameter(KATEGORIE) != null && kategorie.isEmpty()) {
            hinweise.add(new Baustein.Hinweis("Diese Kategorie gibt es nicht. Bitte wählen Sie aus der Liste."));
        }
        if (kontext.parameter(STANDORT) != null && standort.isEmpty()) {
            hinweise.add(new Baustein.Hinweis("Diesen Standort gibt es nicht. Bitte wählen Sie aus der Liste."));
        }
        if (kategorie.isEmpty()) {
            return frageKategorie(hinweise, kategorien, standort);
        }
        if (standort.isEmpty()) {
            return frageStandort(hinweise, kategorie.get(), standorte);
        }

        LocalDate heute = kontext.heute();
        String vonText = kontext.parameter(VON);
        String bisText = kontext.parameter(BIS);
        LocalDate von = datum(vonText);
        LocalDate bis = datum(bisText);
        if (von == null || bis == null) {
            if (vonText != null || bisText != null) {
                hinweise.add(new Baustein.Hinweis("Bitte geben Sie den ersten und den letzten Miettag als Datum an."));
            }
            return frageZeitraum(hinweise, kategorie.get(), standort.get(), heute, von, bis);
        }
        String fehler = pruefeZeitraum(von, bis, heute);
        if (fehler != null) {
            hinweise.add(new Baustein.Hinweis(fehler));
            return frageZeitraum(hinweise, kategorie.get(), standort.get(), heute, von, bis);
        }
        return treffer(kontext.benutzer(), kategorie.get(), standort.get(), von, bis);
    }

    // ---------- Schritte ----------

    private ChatAntwort frageKategorie(List<Baustein> hinweise, Map<Long, String> kategorien,
            Optional<Filter> standort) {
        var bausteine = new ArrayList<>(hinweise);
        if (kategorien.isEmpty()) {
            bausteine.add(text("Zurzeit sind keine Maschinen eingetragen."));
            return new ChatAntwort(bausteine, List.of(new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
        }
        bausteine.add(text("Welche Art von Maschine suchen Sie?"));
        var vorschlaege = new ArrayList<Vorschlag>();
        kategorien.forEach((id, name) -> vorschlaege.add(
                suche(name, auswahl(new Filter(id, name), standort.orElse(null), null, null))));
        vorschlaege.add(suche("Alle Kategorien",
                auswahl(new Filter(null, "alle Kategorien"), standort.orElse(null), null, null)));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort frageStandort(List<Baustein> hinweise, Filter kategorie, Map<Long, String> standorte) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(text(einleitung(kategorie, null) + "An welchem Standort suchen Sie?"));
        var vorschlaege = new ArrayList<Vorschlag>();
        standorte.forEach((id, name) -> vorschlaege.add(
                suche(name, auswahl(kategorie, new Filter(id, name), null, null))));
        vorschlaege.add(suche("Alle Standorte", auswahl(kategorie, new Filter(null, "alle Standorte"), null, null)));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort frageZeitraum(List<Baustein> hinweise, Filter kategorie, Filter standort, LocalDate heute,
            LocalDate von, LocalDate bis) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(text(einleitung(kategorie, standort) + "Für welchen Zeitraum brauchen Sie die Maschine?"));
        LocalDate spaetestens = heute.plusYears(MAX_JAHRE_VORAUS);
        bausteine.add(new Baustein.Zeitraum(heute.toString(), spaetestens.toString(),
                vorbelegung(von, heute, spaetestens), vorbelegung(bis, heute, spaetestens),
                auswahl(kategorie, standort, null, null)));

        LocalDate morgen = heute.plusDays(1);
        LocalDate montag = heute.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate freitag = montag.plusDays(4);
        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(suche("Heute, " + heute.format(TAG_MONAT), auswahl(kategorie, standort, heute, heute)));
        vorschlaege.add(suche("Morgen, " + morgen.format(TAG_MONAT), auswahl(kategorie, standort, morgen, morgen)));
        vorschlaege.add(suche("Nächste Woche, " + montag.format(TAG_MONAT) + "–" + freitag.format(TAG_MONAT),
                auswahl(kategorie, standort, montag, freitag)));
        vorschlaege.add(new Vorschlag("Neue Suche", ChatAktion.MASCHINE_SUCHEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort treffer(ChatBenutzer benutzer, Filter kategorie, Filter standort, LocalDate von,
            LocalDate bis) {
        long tage = ChronoUnit.DAYS.between(von, bis) + 1;
        List<MaschineResponse> treffer = maschineService.verfuegbare(kategorie.id(), standort.id(), von, bis);
        String zeitraum = von.format(DATUM) + " – " + bis.format(DATUM) + " (" + anzahl(tage, "Miettag", "Miettage")
                + "), " + kategorie.name() + ", " + standort.name();

        var bausteine = new ArrayList<Baustein>();
        var vorschlaege = new ArrayList<Vorschlag>();
        if (treffer.isEmpty()) {
            bausteine.add(text("Für " + zeitraum + " ist leider keine passende Maschine frei."));
            vorschlaege.add(suche("Anderen Zeitraum wählen", auswahl(kategorie, standort, null, null)));
            if (kategorie.id() != null) {
                vorschlaege.add(suche("Alle Kategorien",
                        auswahl(new Filter(null, "alle Kategorien"), standort, von, bis)));
            }
            if (standort.id() != null) {
                vorschlaege.add(suche("Alle Standorte",
                        auswahl(kategorie, new Filter(null, "alle Standorte"), von, bis)));
            }
        } else {
            bausteine.add(text(anzahl(treffer.size(), "freie Maschine", "freie Maschinen") + " für " + zeitraum
                    + (treffer.size() > MAX_KARTEN ? ". Hier sind die ersten " + MAX_KARTEN + "." : ":")));
            var karten = treffer.stream().limit(MAX_KARTEN)
                    .map(maschine -> karte(maschine, von, bis, tage, benutzer.darfReservieren()))
                    .toList();
            bausteine.add(new Baustein.Karten(karten));
            vorschlaege.add(suche("Anderen Zeitraum wählen", auswahl(kategorie, standort, null, null)));
        }
        bausteine.add(new Baustein.Links(List.of(new Baustein.Verweis(
                treffer.size() > MAX_KARTEN ? "Alle Treffer in der Suche ansehen" : "In der Suche öffnen",
                suchseite(kategorie, standort, von, bis)))));
        vorschlaege.add(new Vorschlag("Neue Suche", ChatAktion.MASCHINE_SUCHEN));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private static Baustein.Karte karte(MaschineResponse maschine, LocalDate von, LocalDate bis, long tage,
            boolean darfReservieren) {
        var merkmale = new ArrayList<String>();
        merkmale.add(maschine.kategorie() + " · " + maschine.standort());
        merkmale.add("Inventarnummer " + maschine.inventarnummer()
                + (maschine.hersteller() == null || maschine.hersteller().isBlank() ? "" : " · " + maschine.hersteller()));
        merkmale.add((maschine.baujahr() == null ? "" : "Baujahr " + maschine.baujahr() + " · ")
                + euro(maschine.tagesmietpreis()) + " pro Tag");
        BigDecimal gesamt = maschine.tagesmietpreis().multiply(BigDecimal.valueOf(tage));
        Baustein.Verweis reservieren = darfReservieren
                ? new Baustein.Verweis("Diese Maschine reservieren", UriComponentsBuilder.fromPath("/reservieren")
                        .queryParam("maschineId", maschine.id())
                        .queryParam("von", von)
                        .queryParam("bis", bis)
                        .build().toUriString(), ": " + maschine.bezeichnung())
                : null;
        return new Baustein.Karte(maschine.bezeichnung(), merkmale, euro(gesamt),
                "Gesamt für " + anzahl(tage, "Tag", "Tage") + ", zzgl. MwSt.", reservieren);
    }

    // ---------- Pruefung der Angaben ----------

    /** Gewaehlter Filter; {@code id == null} heisst "alle". */
    record Filter(Long id, String name) {
    }

    private static Optional<Filter> filter(String wert, Map<Long, String> erlaubte, String alleName) {
        if (wert == null) {
            return Optional.empty();
        }
        if (ALLE.equals(wert)) {
            return Optional.of(new Filter(null, alleName));
        }
        try {
            long id = Long.parseLong(wert);
            return erlaubte.containsKey(id) ? Optional.of(new Filter(id, erlaubte.get(id))) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static LocalDate datum(String wert) {
        if (wert == null) {
            return null;
        }
        try {
            return LocalDate.parse(wert);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Fehlermeldung oder {@code null}, wenn der Zeitraum passt. */
    static String pruefeZeitraum(LocalDate von, LocalDate bis, LocalDate heute) {
        if (von.isBefore(heute)) {
            return "Der erste Miettag darf nicht in der Vergangenheit liegen.";
        }
        if (bis.isBefore(von)) {
            return "Der letzte Miettag darf nicht vor dem ersten liegen.";
        }
        if (bis.isAfter(heute.plusYears(MAX_JAHRE_VORAUS))) {
            return "Im Chat suche ich Zeiträume bis zu zwei Jahre im Voraus. Für spätere Zeiträume nutzen Sie bitte "
                    + "die Seite „Suchen & Reservieren“.";
        }
        return null;
    }

    // ---------- Hilfen ----------

    /** Bisherige Eingabe wieder ins Formular - aber nur, wenn sie im erlaubten Rahmen liegt. */
    private static String vorbelegung(LocalDate datum, LocalDate fruehestens, LocalDate spaetestens) {
        return datum == null || datum.isBefore(fruehestens) || datum.isAfter(spaetestens) ? null : datum.toString();
    }

    /** Parameter fuer den naechsten Schritt: bisherige Auswahl, leere Angaben weglassen. */
    private static Map<String, String> auswahl(Filter kategorie, Filter standort, LocalDate von, LocalDate bis) {
        var parameter = new HashMap<String, String>();
        if (kategorie != null) {
            parameter.put(KATEGORIE, kategorie.id() == null ? ALLE : kategorie.id().toString());
        }
        if (standort != null) {
            parameter.put(STANDORT, standort.id() == null ? ALLE : standort.id().toString());
        }
        if (von != null && bis != null) {
            parameter.put(VON, von.toString());
            parameter.put(BIS, bis.toString());
        }
        return parameter;
    }

    private static String suchseite(Filter kategorie, Filter standort, LocalDate von, LocalDate bis) {
        return UriComponentsBuilder.fromPath("/suche")
                .queryParamIfPresent("kategorieId", Optional.ofNullable(kategorie.id()))
                .queryParamIfPresent("standortId", Optional.ofNullable(standort.id()))
                .queryParam("von", von)
                .queryParam("bis", bis)
                .build().toUriString();
    }

    /** Bisherige Auswahl als kurzer Satz, z. B. "Kategorie Bagger, Standort Bielefeld. " */
    private static String einleitung(Filter kategorie, Filter standort) {
        String text = kategorie.id() == null ? "Alle Kategorien" : "Kategorie " + kategorie.name();
        if (standort != null) {
            text += standort.id() == null ? ", alle Standorte" : ", Standort " + standort.name();
        }
        return text + ". ";
    }

    private static String standortName(String name, String ort) {
        return ort == null || ort.isBlank() || name.contains(ort) ? name : name + " (" + ort + ")";
    }

    private static Vorschlag suche(String text, Map<String, String> parameter) {
        return new Vorschlag(text, ChatAktion.MASCHINE_SUCHEN, parameter);
    }

    private static Baustein text(String absatz) {
        return new Baustein.Text(List.of(absatz));
    }

    private static String anzahl(long anzahl, String einzahl, String mehrzahl) {
        return anzahl + " " + (anzahl == 1 ? einzahl : mehrzahl);
    }

    static String euro(BigDecimal betrag) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY)).format(betrag)
                + " €";
    }
}
