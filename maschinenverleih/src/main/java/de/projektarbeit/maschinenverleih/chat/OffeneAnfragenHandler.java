package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;

/**
 * Mitarbeiter: "Wie viele offene Anfragen gibt es?" - Zahl der Anfragen, die auf eine Entscheidung warten, und
 * die am laengsten wartenden mit Link. Bestaetigen und ablehnen geht nur auf der Seite der Anfrage.
 */
@Component
public class OffeneAnfragenHandler implements ChatHandler {

    static final int MAX_KARTEN = 5;

    private final ReservierungRepository repository;

    public OffeneAnfragenHandler(ReservierungRepository repository) {
        this.repository = repository;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.OFFENE_ANFRAGEN;
    }

    @Override
    public String bezeichnung() {
        return "Offene Anfragen";
    }

    /** Wer alle Reservierungen sieht, sieht auch die offenen Anfragen (wie /reservierungen?status=ANGEFRAGT). */
    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(RESERVIERUNGEN_ALLE_LESEN);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        List<Reservierung> offene = repository.offeneAnfragenAeltesteZuerst();
        var bausteine = new ArrayList<Baustein>();
        if (offene.isEmpty()) {
            bausteine.add(new Baustein.Text(List.of("Zurzeit gibt es keine offenen Anfragen.")));
        } else {
            bausteine.add(new Baustein.Text(List.of(offene.size() == 1
                    ? "Zurzeit wartet 1 Anfrage auf eine Entscheidung:"
                    : "Zurzeit warten " + offene.size() + " Anfragen auf eine Entscheidung"
                            + (offene.size() > MAX_KARTEN ? ". Die " + MAX_KARTEN + " am längsten wartenden:" : ":"))));
            bausteine.add(new Baustein.Karten(offene.stream().limit(MAX_KARTEN).map(r -> karte(r, kontext)).toList()));
            if (kontext.benutzer().darf(RESERVIERUNGEN_FREIGEBEN)) {
                bausteine.add(new Baustein.Text(List.of("Bestätigen oder ablehnen können Sie auf der Seite der "
                        + "Anfrage – der Hilfe-Assistent selbst ändert nichts.")));
            }
        }
        bausteine.add(new Baustein.Links(List.of(
                new Baustein.Verweis("Alle offenen Anfragen", "/reservierungen?status=ANGEFRAGT"))));
        return new ChatAntwort(bausteine, List.of(
                new Vorschlag("Auswertung", ChatAktion.AUSWERTUNG),
                new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
    }

    private static Baustein.Karte karte(Reservierung r, ChatKontext kontext) {
        Baustein.Karte karte = ReservierungenHandler.karte(r, kontext.benutzer());
        var merkmale = new ArrayList<>(karte.merkmale());
        if (r.getErstelltAm() != null) {
            long tage = ChronoUnit.DAYS.between(r.getErstelltAm().toLocalDate(), kontext.heute());
            merkmale.add("Angefragt am " + ChatFormat.datum(r.getErstelltAm().toLocalDate())
                    + (tage <= 0 ? " (heute)" : tage == 1 ? " (gestern)" : " (vor " + tage + " Tagen)"));
        }
        return new Baustein.Karte(karte.titel(), merkmale, karte.preis(), karte.preisDetail(),
                new Baustein.Verweis("Anfrage öffnen", "/reservierungen/" + r.getId(), ": Anfrage " + r.getId()));
    }
}
