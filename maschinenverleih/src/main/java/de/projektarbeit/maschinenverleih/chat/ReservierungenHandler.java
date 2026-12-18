package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;

/**
 * Status von Reservierungen - nur lesen, der Assistent aendert nichts.
 * <ul>
 *   <li>Kunde: "Ist meine Anfrage bestätigt?" zeigt die laufenden und kommenden eigenen Reservierungen,
 *       "Status von #12" eine eigene Reservierung. Fremde Nummern beantwortet der Assistent genau wie nicht
 *       vorhandene ({@link #keineAuskunft()}) - so verraet er nicht, dass es sie gibt. Wie auf den Seiten
 *       (ZugriffsPruefung) wird das serverseitig geprueft: {@link #erlaubtFuer}.</li>
 *   <li>Mitarbeiter: jede Reservierung ueber ihre Nummer.</li>
 * </ul>
 */
@Component
public class ReservierungenHandler implements ChatHandler {

    static final String NUMMER = "nummer";
    static final int MAX_KARTEN = 5;

    private final ReservierungRepository repository;

    public ReservierungenHandler(ReservierungRepository repository) {
        this.repository = repository;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.RESERVIERUNGEN;
    }

    @Override
    public String bezeichnung() {
        return "Reservierungsstatus";
    }

    /** Wie die Seite /reservierungen (SecurityConfig). */
    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_EIGENE, RESERVIERUNGEN_ALLE_LESEN);
    }

    /** Kunden nur eigene Nummern; fremde und nicht vorhandene sind gleichermassen "nicht erlaubt". */
    @Override
    public boolean erlaubtFuer(ChatBenutzer benutzer, Map<String, String> parameter) {
        Long nummer = PreisHandler.zahl(parameter.get(NUMMER));
        if (parameter.get(NUMMER) == null || nummer == null || benutzer.siehtAlleReservierungen()) {
            return true;
        }
        return benutzer.istKunde()
                && repository.kundeIdVon(nummer).map(kunde -> kunde.equals(benutzer.kundeId())).orElse(false);
    }

    @Override
    public String keineAuskunft() {
        return "Unter Ihren Reservierungen finde ich keine mit dieser Nummer. Alle Ihre Reservierungen sehen Sie "
                + "unter „Meine Reservierungen“.";
    }

    @Override
    @Transactional(readOnly = true)
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        String nummerText = kontext.parameter(NUMMER);
        if (nummerText != null) {
            Long nummer = PreisHandler.zahl(nummerText);
            if (nummer == null) {
                return antwort(List.of(new Baustein.Hinweis("Bitte nennen Sie die Reservierungsnummer als Zahl, "
                        + "z. B. „Status von #12“.")), benutzer);
            }
            var reservierung = repository.mitDetails(nummer)
                    .filter(r -> benutzer.siehtAlleReservierungen() || r.getKunde().getId().equals(benutzer.kundeId()));
            if (reservierung.isEmpty()) {
                return antwort(List.of(new Baustein.Hinweis(benutzer.siehtAlleReservierungen()
                        ? "Eine Reservierung mit der Nummer " + nummer + " gibt es nicht."
                        : keineAuskunft())), benutzer);
            }
            return antwort(List.of(new Baustein.Karten(List.of(karte(reservierung.get(), benutzer)))), benutzer);
        }
        if (!benutzer.istKunde()) {
            return antwort(List.of(new Baustein.Text(List.of("Nennen Sie mir die Nummer einer Reservierung, zum "
                    + "Beispiel „Ist #12 bestätigt?“. Alle Reservierungen finden Sie in der Liste."))), benutzer);
        }
        return eigene(kontext, benutzer);
    }

    /** Laufende und kommende Reservierungen des Kunden, die naechste zuerst. */
    private ChatAntwort eigene(ChatKontext kontext, ChatBenutzer benutzer) {
        List<Reservierung> aktuelle = repository.vonKunde(benutzer.kundeId()).stream()
                .filter(r -> !r.getBis().isBefore(kontext.heute()))
                .filter(r -> r.getStatus() != ReservierungsStatus.STORNIERT)
                .sorted(Comparator.comparing(Reservierung::getVon).thenComparing(Reservierung::getId))
                .toList();
        var bausteine = new ArrayList<Baustein>();
        if (aktuelle.isEmpty()) {
            bausteine.add(new Baustein.Text(List.of("Sie haben zurzeit keine laufenden oder kommenden Reservierungen.")));
        } else {
            long angefragt = aktuelle.stream().filter(r -> r.getStatus() == ReservierungsStatus.ANGEFRAGT).count();
            long bestaetigt = aktuelle.stream().filter(r -> r.getStatus() == ReservierungsStatus.BESTAETIGT).count();
            long abgelehnt = aktuelle.stream().filter(r -> r.getStatus() == ReservierungsStatus.ABGELEHNT).count();
            var teile = new ArrayList<String>();
            if (angefragt > 0) {
                teile.add(ChatFormat.anzahl(angefragt, "offene Anfrage", "offene Anfragen"));
            }
            if (bestaetigt > 0) {
                teile.add(ChatFormat.anzahl(bestaetigt, "bestätigte Reservierung", "bestätigte Reservierungen"));
            }
            if (abgelehnt > 0) {
                teile.add(ChatFormat.anzahl(abgelehnt, "abgelehnte Anfrage", "abgelehnte Anfragen"));
            }
            bausteine.add(new Baustein.Text(List.of("Sie haben " + Platzhalter.aufzaehlung(teile) + "."
                    + (aktuelle.size() > MAX_KARTEN ? " Hier sind die nächsten " + MAX_KARTEN + "." : ""))));
            bausteine.add(new Baustein.Karten(aktuelle.stream().limit(MAX_KARTEN).map(r -> karte(r, benutzer)).toList()));
            if (angefragt > 0) {
                bausteine.add(new Baustein.Text(List.of("Offene Anfragen prüft unsere Sachbearbeitung – Sie erhalten "
                        + "eine E-Mail, sobald sie bestätigt oder abgelehnt sind.")));
            }
        }
        return antwort(bausteine, benutzer);
    }

    private ChatAntwort antwort(List<Baustein> inhalt, ChatBenutzer benutzer) {
        var bausteine = new ArrayList<>(inhalt);
        bausteine.add(new Baustein.Links(List.of(new Baustein.Verweis(
                benutzer.istKunde() ? "Alle meine Reservierungen" : "Alle Reservierungen", "/reservierungen"))));
        var vorschlaege = new ArrayList<Vorschlag>();
        if (benutzer.siehtAlleReservierungen()) {
            vorschlaege.add(new Vorschlag("Offene Anfragen", ChatAktion.OFFENE_ANFRAGEN));
        }
        if (benutzer.darfReservieren()) {
            vorschlaege.add(new Vorschlag("Maschine suchen", ChatAktion.MASCHINE_SUCHEN));
        }
        vorschlaege.add(new Vorschlag("Alle Themen", ChatAktion.THEMEN));
        return new ChatAntwort(bausteine, vorschlaege);
    }

    /** Karte mit Zeitraum, Status (bei Ablehnung mit Begruendung) und Link zur Detailseite. */
    static Baustein.Karte karte(Reservierung r, ChatBenutzer benutzer) {
        var merkmale = new ArrayList<String>();
        merkmale.add(ChatFormat.zeitraum(r.getVon(), r.getBis()));
        merkmale.add("Standort " + r.getMaschine().getStandort().getName());
        if (benutzer.siehtAlleReservierungen()) {
            merkmale.add("Kunde: " + r.getKunde().getAnzeigename());
        }
        merkmale.add("Status: " + switch (r.getStatus()) {
            case ANGEFRAGT -> "Angefragt – wartet auf Bestätigung";
            case BESTAETIGT -> "Bestätigt";
            case ABGELEHNT -> "Abgelehnt" + (r.getAblehnungsgrund() == null || r.getAblehnungsgrund().isBlank()
                    ? "" : " – Grund: " + r.getAblehnungsgrund());
            case STORNIERT -> "Storniert";
        });
        long tage = ChronoUnit.DAYS.between(r.getVon(), r.getBis()) + 1;
        BigDecimal preis = r.getTagesmietpreis().multiply(BigDecimal.valueOf(tage));
        return new Baustein.Karte("Nr. " + r.getId() + " · " + r.getMaschine().getBezeichnung(), merkmale,
                ChatFormat.euro(preis), "voraussichtlich, netto zzgl. MwSt.",
                new Baustein.Verweis("Details ansehen", "/reservierungen/" + r.getId(), ": Reservierung " + r.getId()));
    }
}
