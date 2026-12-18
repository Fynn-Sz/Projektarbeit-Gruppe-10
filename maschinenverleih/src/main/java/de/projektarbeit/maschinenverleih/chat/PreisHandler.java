package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Maschine;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.service.KategorieService;

/**
 * Unverbindliche Preisschaetzung: "Was kostet der Minibagger für 4 Tage?" - Tagesmietpreis mal Miettage, netto.
 * Fehlt die Maschine oder die Dauer, fragt der Assistent nach (Schaltflaechen tragen die bisherigen Angaben
 * mit). Massgeblich bleibt der Preis, den die Reservierung beim Anlegen speichert.
 * <p>
 * Parameter: {@value #MASCHINE} oder {@value #KATEGORIE}, dazu {@value #TAGE} oder {@value #VON}/{@value #BIS}.
 * Sie kommen vom Browser und werden deshalb jedes Mal geprueft.
 */
@Component
public class PreisHandler implements ChatHandler {

    static final String MASCHINE = "maschine";
    static final String KATEGORIE = "kategorie";
    static final String TAGE = "tage";
    static final String VON = "von";
    static final String BIS = "bis";

    static final int MAX_TAGE = 366;
    static final int MAX_KARTEN = 5;
    private static final int[] DAUER_VORSCHLAEGE = { 1, 3, 5, 7, 14 };

    private final MaschineRepository maschineRepository;
    private final KategorieService kategorieService;

    public PreisHandler(MaschineRepository maschineRepository, KategorieService kategorieService) {
        this.maschineRepository = maschineRepository;
        this.kategorieService = kategorieService;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.PREIS;
    }

    @Override
    public String bezeichnung() {
        return "Preisauskunft";
    }

    /** Wer Maschinen mit Preis sehen darf: Suche (Kunden, Sachbearbeitung) oder Maschinenliste (Mitarbeiter). */
    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_EIGENE, RESERVIERUNGEN_ALLE_BEARBEITEN, STAMMDATEN_LESEN);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        var hinweise = new ArrayList<Baustein>();
        List<Maschine> mietbar = maschineRepository.alleMitKategorieUndStandort().stream()
                .filter(m -> m.getStatus() != MaschinenStatus.AUSSER_BETRIEB)
                .toList();

        Maschine maschine = null;
        String maschinenText = kontext.parameter(MASCHINE);
        if (maschinenText != null) {
            Long id = zahl(maschinenText);
            maschine = mietbar.stream().filter(m -> m.getId().equals(id)).findFirst().orElse(null);
            if (maschine == null) {
                hinweise.add(new Baustein.Hinweis("Diese Maschine kenne ich nicht. Bitte wählen Sie eine Kategorie."));
            }
        }
        Long kategorie = null;
        String kategorieText = kontext.parameter(KATEGORIE);
        if (maschine == null && kategorieText != null) {
            Long id = zahl(kategorieText);
            boolean gibtEs = kategorieService.alle().stream().anyMatch(k -> k.id().equals(id));
            if (gibtEs) {
                kategorie = id;
            } else {
                hinweise.add(new Baustein.Hinweis("Diese Kategorie gibt es nicht. Bitte wählen Sie aus der Liste."));
            }
        }

        LocalDate von = datum(kontext.parameter(VON));
        LocalDate bis = datum(kontext.parameter(BIS));
        Integer tage = null;
        if (von != null && bis != null && !bis.isBefore(von) && ChronoUnit.DAYS.between(von, bis) < MAX_TAGE) {
            tage = (int) ChronoUnit.DAYS.between(von, bis) + 1;
        } else {
            von = null;
            bis = null;
            String tageText = kontext.parameter(TAGE);
            if (tageText != null) {
                Long anzahl = zahl(tageText);
                if (anzahl != null && anzahl >= 1 && anzahl <= MAX_TAGE) {
                    tage = anzahl.intValue();
                } else {
                    hinweise.add(new Baustein.Hinweis("Bitte wählen Sie eine Mietdauer zwischen 1 und " + MAX_TAGE
                            + " Tagen."));
                }
            }
        }

        if (maschine == null && kategorie == null) {
            return frageKategorie(hinweise, tage, von, bis);
        }
        if (tage == null) {
            return frageDauer(hinweise, maschine, kategorie);
        }
        List<Maschine> auswahl = maschine != null ? List.of(maschine) : inKategorie(mietbar, kategorie);
        return schaetzung(hinweise, auswahl, maschine != null, kategorie, tage, von, bis);
    }

    private ChatAntwort frageKategorie(List<Baustein> hinweise, Integer tage, LocalDate von, LocalDate bis) {
        var bausteine = new ArrayList<>(hinweise);
        var kategorien = kategorieService.alle();
        if (kategorien.isEmpty()) {
            bausteine.add(text("Zurzeit sind keine Maschinen eingetragen."));
            return new ChatAntwort(bausteine, List.of(new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
        }
        bausteine.add(text("Für welche Art von Maschine möchten Sie den Preis wissen?"));
        var vorschlaege = new ArrayList<Vorschlag>();
        kategorien.forEach(k -> {
            var parameter = dauer(tage, von, bis);
            parameter.put(KATEGORIE, k.id().toString());
            vorschlaege.add(new Vorschlag(k.name(), ChatAktion.PREIS, parameter));
        });
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort frageDauer(List<Baustein> hinweise, Maschine maschine, Long kategorie) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(text("Für wie viele Miettage soll ich den Preis berechnen? Sie können auch schreiben, "
                + "z. B. „Was kostet " + (maschine != null ? "die Maschine" : "das") + " für 4 Tage?“"));
        var vorschlaege = new ArrayList<Vorschlag>();
        for (int anzahl : DAUER_VORSCHLAEGE) {
            var parameter = auswahl(maschine, kategorie);
            parameter.put(TAGE, String.valueOf(anzahl));
            vorschlaege.add(new Vorschlag(ChatFormat.anzahl(anzahl, "Tag", "Tage"), ChatAktion.PREIS, parameter));
        }
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort schaetzung(List<Baustein> hinweise, List<Maschine> maschinen, boolean eineMaschine,
            Long kategorie, int tage, LocalDate von, LocalDate bis) {
        var bausteine = new ArrayList<>(hinweise);
        var vorschlaege = new ArrayList<Vorschlag>();
        String dauer = von != null ? ChatFormat.zeitraum(von, bis) : ChatFormat.anzahl(tage, "Miettag", "Miettage");
        if (maschinen.isEmpty()) {
            bausteine.add(text("In dieser Kategorie haben wir zurzeit keine Maschine zu vermieten."));
        } else if (eineMaschine) {
            Maschine m = maschinen.getFirst();
            bausteine.add(text("Unverbindliche Schätzung für " + m.getBezeichnung() + ", " + dauer + ": "
                    + ChatFormat.anzahl(tage, "Tag", "Tage") + " × " + ChatFormat.euro(m.getTagesmietpreis()) + " = "
                    + ChatFormat.euro(gesamt(m, tage)) + " netto, zzgl. 19 % MwSt."));
            bausteine.add(new Baustein.Karten(List.of(karte(m, tage))));
        } else {
            BigDecimal min = maschinen.stream().map(Maschine::getTagesmietpreis).min(Comparator.naturalOrder()).orElseThrow();
            BigDecimal max = maschinen.stream().map(Maschine::getTagesmietpreis).max(Comparator.naturalOrder()).orElseThrow();
            String kategorieName = maschinen.getFirst().getKategorie().getName();
            String spanne = min.compareTo(max) == 0 ? ChatFormat.euro(min)
                    : "zwischen " + ChatFormat.euro(min) + " und " + ChatFormat.euro(max);
            bausteine.add(text("In der Kategorie " + kategorieName + " kosten unsere Maschinen " + spanne
                    + " pro Tag (netto). Unverbindliche Schätzung für " + dauer
                    + (maschinen.size() > MAX_KARTEN ? " – die " + MAX_KARTEN + " günstigsten:" : ":")));
            bausteine.add(new Baustein.Karten(maschinen.stream()
                    .sorted(Comparator.comparing(Maschine::getTagesmietpreis).thenComparing(Maschine::getBezeichnung))
                    .limit(MAX_KARTEN)
                    .map(m -> karte(m, tage))
                    .toList()));
        }
        bausteine.add(text("Maßgeblich ist der Preis, der bei der Reservierung gespeichert wird. Ob eine Maschine im "
                + "Zeitraum frei ist, zeigt die Suche."));

        Long kategorieFuerSuche = eineMaschine && !maschinen.isEmpty() ? maschinen.getFirst().getKategorie().getId()
                : kategorie;
        var suche = new HashMap<String, String>();
        if (kategorieFuerSuche != null) {
            suche.put(MaschinenSucheHandler.KATEGORIE, kategorieFuerSuche.toString());
        }
        if (von != null) {
            suche.put(MaschinenSucheHandler.VON, von.toString());
            suche.put(MaschinenSucheHandler.BIS, bis.toString());
        }
        vorschlaege.add(new Vorschlag("Verfügbarkeit prüfen", ChatAktion.MASCHINE_SUCHEN, suche));
        vorschlaege.add(new Vorschlag("Andere Mietdauer", ChatAktion.PREIS,
                auswahl(eineMaschine && !maschinen.isEmpty() ? maschinen.getFirst() : null, kategorie)));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private static Baustein.Karte karte(Maschine m, int tage) {
        var merkmale = List.of(m.getKategorie().getName() + " · " + m.getStandort().getName(),
                "Inventarnummer " + m.getInventarnummer(),
                ChatFormat.euro(m.getTagesmietpreis()) + " pro Tag");
        return new Baustein.Karte(m.getBezeichnung(), merkmale, ChatFormat.euro(gesamt(m, tage)),
                "Gesamt für " + ChatFormat.anzahl(tage, "Tag", "Tage") + ", netto zzgl. MwSt.", null);
    }

    private static BigDecimal gesamt(Maschine m, int tage) {
        return m.getTagesmietpreis().multiply(BigDecimal.valueOf(tage));
    }

    private static List<Maschine> inKategorie(List<Maschine> maschinen, Long kategorie) {
        return maschinen.stream().filter(m -> m.getKategorie().getId().equals(kategorie)).toList();
    }

    private static HashMap<String, String> auswahl(Maschine maschine, Long kategorie) {
        var parameter = new HashMap<String, String>();
        if (maschine != null) {
            parameter.put(MASCHINE, maschine.getId().toString());
        } else if (kategorie != null) {
            parameter.put(KATEGORIE, kategorie.toString());
        }
        return parameter;
    }

    private static HashMap<String, String> dauer(Integer tage, LocalDate von, LocalDate bis) {
        var parameter = new HashMap<String, String>();
        if (von != null && bis != null) {
            parameter.put(VON, von.toString());
            parameter.put(BIS, bis.toString());
        } else if (tage != null) {
            parameter.put(TAGE, tage.toString());
        }
        return parameter;
    }

    static Long zahl(String text) {
        if (text == null || !text.matches("\\d{1,18}")) {
            return null;
        }
        return Long.parseLong(text);
    }

    private static LocalDate datum(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Baustein text(String absatz) {
        return new Baustein.Text(List.of(absatz));
    }

    /** Fuer Schaltflaechen anderer Handler: Preis fuer diese Maschine erfragen. */
    static Vorschlag vorschlag(Long maschineId) {
        return new Vorschlag("Preis berechnen", ChatAktion.PREIS, Map.of(MASCHINE, maschineId.toString()));
    }
}
