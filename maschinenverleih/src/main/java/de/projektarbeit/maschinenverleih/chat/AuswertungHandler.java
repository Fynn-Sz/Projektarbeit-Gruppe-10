package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.service.AuswertungService;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Auswertung;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Gruppe;
import de.projektarbeit.maschinenverleih.service.AuswertungService.StatusFilter;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Zeile;

/**
 * Mitarbeiter: Auswertung der Reservierungen als Tabelle, z. B. "Ich brauche eine Auswertung der Buchungen aus
 * dem Jahr 2026 mit Untergliederung für jeden Monat". Fehlen Zeitraum oder Gliederung, fragt der Assistent nach.
 * Die Zahlen berechnet der {@link AuswertungService} - dort wird auch entschieden, ob der Umsatz gezeigt wird.
 * <p>
 * Parameter: {@value #VON}, {@value #BIS} (ISO-Datum), {@value #GRUPPE} ({@link Gruppe}),
 * {@value #STATUS} ({@link StatusFilter}, ohne Angabe: bestaetigte Reservierungen).
 */
@Component
public class AuswertungHandler implements ChatHandler {

    static final String VON = "von";
    static final String BIS = "bis";
    static final String GRUPPE = "gruppe";
    static final String STATUS = "status";

    /** Mehr Zeilen fasst der Chat zu "Übrige" zusammen; die Excel-Datei enthaelt immer alle. */
    static final int MAX_ZEILEN = 12;

    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMAN);
    private static final List<Gruppe> VORSCHLAGS_REIHENFOLGE = List.of(Gruppe.MONAT, Gruppe.KATEGORIE,
            Gruppe.STANDORT, Gruppe.MASCHINE, Gruppe.KUNDE, Gruppe.QUARTAL, Gruppe.GESAMT);

    private final AuswertungService service;

    public AuswertungHandler(AuswertungService service) {
        this.service = service;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.AUSWERTUNG;
    }

    @Override
    public String bezeichnung() {
        return "Auswertung";
    }

    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_ALLE_LESEN);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        var hinweise = new ArrayList<Baustein>();
        StatusFilter status = StatusFilter.BESTAETIGT;
        String statusText = kontext.parameter(STATUS);
        if (statusText != null) {
            try {
                status = StatusFilter.valueOf(statusText);
            } catch (IllegalArgumentException e) {
                hinweise.add(new Baustein.Hinweis("Diesen Status kenne ich nicht – ich zähle die bestätigten "
                        + "Reservierungen."));
            }
        }
        Gruppe gruppe = null;
        String gruppeText = kontext.parameter(GRUPPE);
        if (gruppeText != null) {
            try {
                gruppe = Gruppe.valueOf(gruppeText);
            } catch (IllegalArgumentException e) {
                hinweise.add(new Baustein.Hinweis("Diese Gliederung kenne ich nicht. Bitte wählen Sie aus der Liste."));
            }
        }

        LocalDate von = datum(kontext.parameter(VON));
        LocalDate bis = datum(kontext.parameter(BIS));
        if (kontext.parameter(VON) != null || kontext.parameter(BIS) != null) {
            String fehler = von == null || bis == null ? "Bitte geben Sie Anfang und Ende des Zeitraums als Datum an."
                    : pruefeZeitraum(von, bis, kontext.heute());
            if (fehler != null) {
                hinweise.add(new Baustein.Hinweis(fehler));
                von = null;
                bis = null;
            }
        }
        if (von == null) {
            return frageZeitraum(hinweise, gruppe, status, kontext.heute());
        }
        if (gruppe == null) {
            return frageGruppe(hinweise, von, bis, status);
        }
        try {
            return ergebnis(hinweise, service.erstelle(von, bis, gruppe, status), kontext.benutzer());
        } catch (ResponseStatusException e) {
            hinweise.add(new Baustein.Hinweis(e.getReason()));
            return frageZeitraum(hinweise, gruppe, status, kontext.heute());
        }
    }

    // ---------- Nachfragen ----------

    private ChatAntwort frageZeitraum(List<Baustein> hinweise, Gruppe gruppe, StatusFilter status, LocalDate heute) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(text("Für welchen Zeitraum soll ich auswerten? Sie können ihn auch schreiben, z. B. "
                + "„Buchungen vom 1.3. bis 31.5.2026“ oder „Auswertung 1. Quartal 2026 pro Kategorie“."));
        int jahr = heute.getYear();
        YearMonth monat = YearMonth.from(heute);
        LocalDate quartal = LocalDate.of(jahr, (heute.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1, 1);
        LocalDate vorquartal = quartal.minusMonths(3);
        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(auswertung("Dieses Jahr (" + jahr + ")", LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31),
                gruppe, status));
        vorschlaege.add(auswertung("Letztes Jahr (" + (jahr - 1) + ")", LocalDate.of(jahr - 1, 1, 1),
                LocalDate.of(jahr - 1, 12, 31), gruppe, status));
        vorschlaege.add(auswertung("Dieses Quartal (" + quartalName(quartal) + ")", quartal,
                quartal.plusMonths(3).minusDays(1), gruppe, status));
        vorschlaege.add(auswertung("Letztes Quartal (" + quartalName(vorquartal) + ")", vorquartal,
                quartal.minusDays(1), gruppe, status));
        vorschlaege.add(auswertung("Dieser Monat (" + monat.atDay(1).format(MONAT) + ")", monat.atDay(1),
                monat.atEndOfMonth(), gruppe, status));
        vorschlaege.add(auswertung("Letzter Monat (" + monat.minusMonths(1).atDay(1).format(MONAT) + ")",
                monat.minusMonths(1).atDay(1), monat.minusMonths(1).atEndOfMonth(), gruppe, status));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort frageGruppe(List<Baustein> hinweise, LocalDate von, LocalDate bis, StatusFilter status) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(text(status.getBezeichnung() + " vom " + ChatFormat.datum(von) + " bis " + ChatFormat.datum(bis)
                + ". Wie soll ich die Zahlen gliedern?"));
        var vorschlaege = new ArrayList<Vorschlag>();
        for (Gruppe g : Gruppe.values()) {
            vorschlaege.add(auswertung(g == Gruppe.GESAMT ? "Nur Gesamtsumme" : beschriftung(g), von, bis, g, status));
        }
        return new ChatAntwort(bausteine, vorschlaege);
    }

    // ---------- Ergebnis ----------

    private ChatAntwort ergebnis(List<Baustein> hinweise, Auswertung a, ChatBenutzer benutzer) {
        var bausteine = new ArrayList<>(hinweise);
        var erlaeuterung = new ArrayList<String>();
        erlaeuterung.add("Gezählt wird jede Reservierung mit mindestens einem Miettag im Zeitraum; Miettage"
                + (a.mitUmsatz() ? " und Umsatz (netto, wie in der Abrechnung)" : "") + " nur für die Tage im Zeitraum."
                + (a.gruppe().istZeitlich() ? " Über einen Monatswechsel zählt eine Reservierung in beiden Zeilen, in "
                        + "der Summe einmal." : ""));
        if (!a.mitUmsatz() && benutzer.darf(ABRECHNUNG_EXPORTIEREN)) {
            erlaeuterung.add("Umsätze gibt es nur für bestätigte Reservierungen.");
        } else if (!a.mitUmsatz() && a.status() == StatusFilter.BESTAETIGT) {
            erlaeuterung.add("Umsätze zeige ich nur Benutzern mit Zugriff auf die Abrechnung.");
        }
        bausteine.add(new Baustein.Text(erlaeuterung));
        bausteine.add(tabelle(a));

        var links = new ArrayList<Baustein.Verweis>();
        links.add(Baustein.Verweis.datei("Als Excel-Datei herunterladen", UriComponentsBuilder.fromPath("/auswertung/export")
                .queryParam("von", a.von())
                .queryParam("bis", a.bis())
                .queryParam("gruppe", a.gruppe().name())
                .queryParam("status", a.status().name())
                .build().toUriString()));
        if (benutzer.darf(ABRECHNUNG_EXPORTIEREN)) {
            links.add(new Baustein.Verweis("Abrechnung für diesen Zeitraum", UriComponentsBuilder.fromPath("/abrechnung")
                    .queryParam("von", a.von())
                    .queryParam("bis", a.bis())
                    .build().toUriString()));
        }
        bausteine.add(new Baustein.Links(links));

        var vorschlaege = new ArrayList<Vorschlag>();
        VORSCHLAGS_REIHENFOLGE.stream().filter(g -> g != a.gruppe()).limit(3)
                .forEach(g -> vorschlaege.add(auswertung(beschriftung(g), a.von(), a.bis(), g, a.status())));
        var andereGliederung = new HashMap<String, String>();
        andereGliederung.put(VON, a.von().toString());
        andereGliederung.put(BIS, a.bis().toString());
        andereGliederung.put(STATUS, a.status().name());
        vorschlaege.add(new Vorschlag("Andere Gliederung", ChatAktion.AUSWERTUNG, andereGliederung));
        vorschlaege.add(new Vorschlag("Anderer Zeitraum", ChatAktion.AUSWERTUNG,
                Map.of(GRUPPE, a.gruppe().name(), STATUS, a.status().name())));
        StatusFilter anderer = a.status() == StatusFilter.BESTAETIGT ? StatusFilter.ALLE : StatusFilter.BESTAETIGT;
        vorschlaege.add(auswertung(anderer == StatusFilter.ALLE ? "Alle Status zählen" : "Nur bestätigte zählen",
                a.von(), a.bis(), a.gruppe(), anderer));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    static Baustein.Tabelle tabelle(Auswertung a) {
        var spalten = new ArrayList<>(List.of(a.gruppe().getSpalte(), "Reservierungen", "Miettage"));
        if (a.mitUmsatz()) {
            spalten.add("Umsatz netto");
        }
        List<Zeile> zeilen = a.zeilen();
        if (!a.gruppe().istZeitlich() && zeilen.size() > MAX_ZEILEN) {
            // Jede Reservierung steht hier in genau einer Zeile - die uebrigen lassen sich einfach addieren
            List<Zeile> rest = zeilen.subList(MAX_ZEILEN - 1, zeilen.size());
            var uebrige = new Zeile("Übrige (" + rest.size() + ")", rest.stream().mapToLong(Zeile::anzahl).sum(),
                    rest.stream().mapToLong(Zeile::miettage).sum(),
                    a.mitUmsatz() ? rest.stream().map(Zeile::umsatz).reduce(java.math.BigDecimal.ZERO,
                            java.math.BigDecimal::add) : null);
            zeilen = new ArrayList<>(zeilen.subList(0, MAX_ZEILEN - 1));
            zeilen.add(uebrige);
        }
        String titel = a.status().getBezeichnung() + " " + a.gruppe().getBezeichnung() + ", "
                + ChatFormat.datum(a.von()) + " – " + ChatFormat.datum(a.bis());
        return new Baustein.Tabelle(titel, spalten, zeilen.stream().map(z -> werte(z, a.mitUmsatz())).toList(),
                a.gruppe() == Gruppe.GESAMT ? null : werte(a.summe(), a.mitUmsatz()));
    }

    private static List<String> werte(Zeile z, boolean mitUmsatz) {
        var werte = new ArrayList<>(List.of(z.bezeichnung(), ChatFormat.zahl(z.anzahl()), ChatFormat.zahl(z.miettage())));
        if (mitUmsatz) {
            werte.add(ChatFormat.euro(z.umsatz()));
        }
        return werte;
    }

    // ---------- Hilfen ----------

    /** Fehlermeldung oder {@code null}. */
    static String pruefeZeitraum(LocalDate von, LocalDate bis, LocalDate heute) {
        if (bis.isBefore(von)) {
            return "Das Ende des Zeitraums darf nicht vor dem Anfang liegen.";
        }
        if (ChronoUnit.DAYS.between(von, bis) + 1 > AuswertungService.MAX_TAGE) {
            return "Der Zeitraum darf höchstens " + AuswertungService.MAX_TAGE + " Tage lang sein – werten Sie "
                    + "längere Zeiträume bitte jahresweise aus.";
        }
        if (von.getYear() < 2000 || bis.isAfter(heute.plusYears(2))) {
            return "Bitte wählen Sie einen Zeitraum zwischen dem Jahr 2000 und zwei Jahren in der Zukunft.";
        }
        return null;
    }

    private static Vorschlag auswertung(String text, LocalDate von, LocalDate bis, Gruppe gruppe, StatusFilter status) {
        var parameter = new HashMap<String, String>();
        parameter.put(VON, von.toString());
        parameter.put(BIS, bis.toString());
        if (gruppe != null) {
            parameter.put(GRUPPE, gruppe.name());
        }
        parameter.put(STATUS, status.name());
        return new Vorschlag(text, ChatAktion.AUSWERTUNG, parameter);
    }

    /** "Pro Monat" */
    private static String beschriftung(Gruppe gruppe) {
        String b = gruppe.getBezeichnung();
        return Character.toUpperCase(b.charAt(0)) + b.substring(1);
    }

    private static String quartalName(LocalDate start) {
        return "Q" + start.get(IsoFields.QUARTER_OF_YEAR) + " " + start.getYear();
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
}
