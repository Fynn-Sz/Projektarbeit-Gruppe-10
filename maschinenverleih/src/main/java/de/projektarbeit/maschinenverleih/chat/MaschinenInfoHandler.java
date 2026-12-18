package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.HISTORIE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;

import java.time.LocalDate;
import java.util.ArrayList;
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
 * Daten einer Maschine: "Welches Baujahr hat der Radlader?", "Wo steht die Rüttelplatte?". Kunden sehen, was
 * auch die Suche zeigt (Kategorie, Standort, Hersteller, Baujahr, Preis); Mitarbeiter mit Zugriff auf die
 * Maschinenliste zusaetzlich Betriebsstunden, Wartung und Garantie. Maschinen "Außer Betrieb" sieht nur, wer
 * die Maschinenliste sehen darf.
 * <p>
 * Parameter: {@value #MASCHINE} (ID) oder {@value #KATEGORIE} (ID) - bei mehreren Maschinen fragt der Assistent,
 * welche gemeint ist.
 */
@Component
public class MaschinenInfoHandler implements ChatHandler {

    static final String MASCHINE = "maschine";
    static final String KATEGORIE = "kategorie";

    /** Hoechstens so viele Maschinen als Auswahl-Schaltflaechen, sonst Link zur Liste. */
    static final int MAX_AUSWAHL = 8;

    private final MaschineRepository maschineRepository;
    private final KategorieService kategorieService;

    public MaschinenInfoHandler(MaschineRepository maschineRepository, KategorieService kategorieService) {
        this.maschineRepository = maschineRepository;
        this.kategorieService = kategorieService;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.MASCHINEN_INFO;
    }

    @Override
    public String bezeichnung() {
        return "Maschinendaten";
    }

    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_EIGENE, RESERVIERUNGEN_ALLE_BEARBEITEN, STAMMDATEN_LESEN);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        boolean mitarbeiter = benutzer.darf(STAMMDATEN_LESEN);
        List<Maschine> sichtbar = maschineRepository.alleMitKategorieUndStandort().stream()
                .filter(m -> mitarbeiter || m.getStatus() != MaschinenStatus.AUSSER_BETRIEB)
                .toList();
        var hinweise = new ArrayList<Baustein>();

        String maschinenText = kontext.parameter(MASCHINE);
        if (maschinenText != null) {
            Long id = PreisHandler.zahl(maschinenText);
            var maschine = sichtbar.stream().filter(m -> m.getId().equals(id)).findFirst();
            if (maschine.isPresent()) {
                return details(maschine.get(), benutzer, kontext.heute());
            }
            hinweise.add(new Baustein.Hinweis("Diese Maschine kenne ich nicht. Bitte wählen Sie aus der Liste."));
        }
        String kategorieText = kontext.parameter(KATEGORIE);
        if (kategorieText != null && hinweise.isEmpty()) {
            Long id = PreisHandler.zahl(kategorieText);
            var kategorie = kategorieService.alle().stream().filter(k -> k.id().equals(id)).findFirst();
            if (kategorie.isPresent()) {
                List<Maschine> inKategorie = sichtbar.stream().filter(m -> m.getKategorie().getId().equals(id)).toList();
                if (inKategorie.size() == 1) {
                    return details(inKategorie.getFirst(), benutzer, kontext.heute());
                }
                return frageMaschine(kategorie.get().name(), inKategorie, mitarbeiter);
            }
            hinweise.add(new Baustein.Hinweis("Diese Kategorie gibt es nicht. Bitte wählen Sie aus der Liste."));
        }
        return frageKategorie(hinweise);
    }

    private ChatAntwort frageKategorie(List<Baustein> hinweise) {
        var bausteine = new ArrayList<>(hinweise);
        bausteine.add(new Baustein.Text(List.of("Zu welcher Maschine möchten Sie etwas wissen? Wählen Sie zuerst die "
                + "Kategorie – oder nennen Sie die Maschine, z. B. „Welches Baujahr hat der Minibagger?“")));
        var vorschlaege = new ArrayList<Vorschlag>();
        kategorieService.alle().forEach(k -> vorschlaege.add(
                new Vorschlag(k.name(), ChatAktion.MASCHINEN_INFO, Map.of(KATEGORIE, k.id().toString()))));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort frageMaschine(String kategorie, List<Maschine> maschinen, boolean mitarbeiter) {
        if (maschinen.isEmpty()) {
            return new ChatAntwort(List.of(new Baustein.Text(List.of("In der Kategorie " + kategorie
                    + " haben wir zurzeit keine Maschine."))), List.of(new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
        }
        var bausteine = new ArrayList<Baustein>();
        bausteine.add(new Baustein.Text(List.of("In der Kategorie " + kategorie + " gibt es "
                + ChatFormat.anzahl(maschinen.size(), "Maschine", "Maschinen") + ". Welche meinen Sie?")));
        var vorschlaege = new ArrayList<Vorschlag>();
        maschinen.stream().limit(MAX_AUSWAHL).forEach(m -> vorschlaege.add(new Vorschlag(
                m.getBezeichnung() + " (" + m.getStandort().getName() + ")", ChatAktion.MASCHINEN_INFO,
                Map.of(MASCHINE, m.getId().toString()))));
        if (maschinen.size() > MAX_AUSWAHL) {
            bausteine.add(new Baustein.Links(List.of(mitarbeiter
                    ? new Baustein.Verweis("Alle Maschinen in der Maschinenliste", "/maschinen")
                    : new Baustein.Verweis("Alle Maschinen in der Suche", "/suche"))));
        }
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    private ChatAntwort details(Maschine m, ChatBenutzer benutzer, LocalDate heute) {
        var daten = new ArrayList<String>();
        daten.add("Kategorie: " + m.getKategorie().getName());
        daten.add("Standort: " + m.getStandort().getName());
        if (m.getHersteller() != null && !m.getHersteller().isBlank()) {
            daten.add("Hersteller: " + m.getHersteller());
        }
        daten.add("Baujahr: " + (m.getBaujahr() == null ? "keine Angabe" : m.getBaujahr()));
        daten.add("Inventarnummer: " + m.getInventarnummer());
        daten.add("Tagesmietpreis: " + ChatFormat.euro(m.getTagesmietpreis()) + " netto");
        daten.add("Status: " + m.getStatus().getBezeichnung());
        if (benutzer.darf(STAMMDATEN_LESEN)) {
            if (m.getBetriebsstunden() != null) {
                daten.add("Betriebsstunden: " + ChatFormat.zahl(m.getBetriebsstunden()));
            }
            if (m.getWartungsintervallStd() != null && m.getWartungsintervallStd() > 0) {
                daten.add("Wartungsintervall: alle " + ChatFormat.zahl(m.getWartungsintervallStd()) + " Betriebsstunden");
            }
            daten.add("Garantie bis: " + (m.getGarantieBis() == null ? "keine Angabe"
                    : ChatFormat.datum(m.getGarantieBis()) + (m.getGarantieBis().isBefore(heute) ? " (abgelaufen)" : "")));
        }

        var bausteine = new ArrayList<Baustein>();
        bausteine.add(new Baustein.Text(List.of("Daten der Maschine " + m.getBezeichnung() + ":")));
        bausteine.add(new Baustein.Liste(daten, false));
        var links = new ArrayList<Baustein.Verweis>();
        if (benutzer.darf(STAMMDATEN_BEARBEITEN)) {
            links.add(new Baustein.Verweis("Maschine bearbeiten", "/maschinen/" + m.getId() + "/bearbeiten",
                    ": " + m.getBezeichnung()));
        } else if (benutzer.darf(STAMMDATEN_LESEN)) {
            links.add(new Baustein.Verweis("Zur Maschinenliste", "/maschinen"));
        }
        if (benutzer.darf(HISTORIE_LESEN)) {
            links.add(new Baustein.Verweis("Änderungshistorie", "/maschinen/" + m.getId() + "/historie",
                    ": " + m.getBezeichnung()));
        }
        if (!links.isEmpty()) {
            bausteine.add(new Baustein.Links(links));
        }

        var vorschlaege = new ArrayList<Vorschlag>();
        vorschlaege.add(new Vorschlag("Verfügbarkeit prüfen", ChatAktion.MASCHINE_SUCHEN,
                Map.of(MaschinenSucheHandler.KATEGORIE, m.getKategorie().getId().toString())));
        vorschlaege.add(PreisHandler.vorschlag(m.getId()));
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }
}
