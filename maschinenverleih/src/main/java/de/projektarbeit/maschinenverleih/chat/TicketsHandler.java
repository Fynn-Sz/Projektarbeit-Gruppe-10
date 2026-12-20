package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.projektarbeit.maschinenverleih.dto.TicketResponse;
import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.repository.TicketRepository;

/**
 * Auskunft ueber offene Anliegen bzw. Tickets (US 17, Teil F) - nur lesend, der Assistent aendert nichts:
 * <ul>
 *   <li>Kunde: Status seiner noch nicht abgeschlossenen Anliegen (hoechstens 5 Karten, ohne Mitarbeiternamen,
 *       Prioritaet oder Kanal).</li>
 *   <li>Mitarbeiter: Anzahl offener Tickets und die 5 dringendsten nach Prioritaet und Eingang.</li>
 * </ul>
 */
@Component
public class TicketsHandler implements ChatHandler {

    static final int MAX_KARTEN = 5;

    private static final Comparator<Ticket> DRINGLICHKEIT = Comparator
            .comparingInt((Ticket t) -> t.getPrioritaet().getRang())
            .thenComparing(Ticket::getErstelltAm)
            .thenComparing(Ticket::getId);

    private final TicketRepository repository;

    public TicketsHandler(TicketRepository repository) {
        this.repository = repository;
    }

    @Override
    public ChatAktion aktion() {
        return ChatAktion.TICKETS;
    }

    @Override
    public String bezeichnung() {
        return "Anliegen und Tickets";
    }

    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(TICKETS_EIGENE, TICKETS_ALLE_LESEN);
    }

    @Override
    @Transactional(readOnly = true)
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        if (benutzer.siehtAlleTickets()) {
            return fuerMitarbeiter(kontext.heute());
        }
        return fuerKunde(benutzer);
    }

    private ChatAntwort fuerMitarbeiter(LocalDate heute) {
        List<Ticket> offene = repository.alleMitDetails().stream()
                .filter(t -> t.getStatus().istOffen())
                .sorted(DRINGLICHKEIT)
                .toList();
        var bausteine = new ArrayList<Baustein>();
        if (offene.isEmpty()) {
            bausteine.add(new Baustein.Text(List.of("Zurzeit gibt es keine offenen Tickets.")));
        } else {
            bausteine.add(new Baustein.Text(List.of(offene.size() == 1
                    ? "Zurzeit ist 1 Ticket offen:"
                    : "Zurzeit sind " + offene.size() + " Tickets offen"
                            + (offene.size() > MAX_KARTEN ? ". Die " + MAX_KARTEN + " dringendsten:" : ":"))));
            bausteine.add(new Baustein.Karten(offene.stream().limit(MAX_KARTEN)
                    .map(t -> karteMitarbeiter(t, heute)).toList()));
            bausteine.add(new Baustein.Text(List.of(
                    "Bearbeiten oder beantworten können Sie Tickets auf der jeweiligen Seite – der Hilfe-Assistent selbst ändert nichts.")));
        }
        bausteine.add(new Baustein.Links(List.of(new Baustein.Verweis("Alle Tickets", "/tickets"))));
        return new ChatAntwort(bausteine, List.of(
                new Vorschlag("Ticket anlegen", ChatAktion.TICKET_MELDEN),
                new Vorschlag("Offene Anfragen", ChatAktion.OFFENE_ANFRAGEN),
                new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
    }

    private ChatAntwort fuerKunde(ChatBenutzer benutzer) {
        List<Ticket> offene = repository.vonKunde(benutzer.kundeId()).stream()
                .filter(t -> t.getStatus() != TicketStatus.GESCHLOSSEN)
                .toList();
        var bausteine = new ArrayList<Baustein>();
        if (offene.isEmpty()) {
            bausteine.add(new Baustein.Text(List.of("Sie haben zurzeit keine offenen Anliegen.")));
        } else {
            bausteine.add(new Baustein.Text(List.of(
                    "Sie haben " + ChatFormat.anzahl(offene.size(), "offenes Anliegen", "offene Anliegen") + "."
                            + (offene.size() > MAX_KARTEN ? " Hier sind die aktuellsten " + MAX_KARTEN + ":" : ""))));
            bausteine.add(new Baustein.Karten(offene.stream().limit(MAX_KARTEN)
                    .map(TicketsHandler::karteKunde).toList()));
        }
        bausteine.add(new Baustein.Links(List.of(new Baustein.Verweis("Meine Anliegen", "/tickets"))));
        return new ChatAntwort(bausteine, List.of(
                new Vorschlag("Anliegen melden", ChatAktion.TICKET_MELDEN),
                new Vorschlag("Meine Reservierungen", ChatAktion.RESERVIERUNGEN),
                new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
    }

    private static Baustein.Karte karteMitarbeiter(Ticket t, LocalDate heute) {
        var merkmale = new ArrayList<String>();
        merkmale.add("Art: " + t.getTyp().getBezeichnung() + " · Priorität: " + t.getPrioritaet().getBezeichnung());
        if (t.getKunde() != null) {
            merkmale.add("Kunde: " + t.getKunde().getAnzeigename());
        } else if (t.getMaschine() != null) {
            merkmale.add("Maschine: " + t.getMaschine().getBezeichnung() + " (" + t.getMaschine().getInventarnummer() + ")");
        }
        merkmale.add("Status: " + t.getStatus().getBezeichnung()
                + " · Zuständig: " + (t.getZustaendig() != null ? t.getZustaendig().getBenutzername() : "nicht zugewiesen"));
        if (t.getErstelltAm() != null) {
            merkmale.add("Eingang: " + ChatFormat.datum(t.getErstelltAm().toLocalDate())
                    + " (" + TicketResponse.wartezeitText(t.getErstelltAm(), heute) + ")");
        }
        return new Baustein.Karte("Ticket Nr. " + t.getId() + " · " + t.getBetreff(), merkmale, null, null,
                new Baustein.Verweis("Ticket öffnen", "/tickets/" + t.getId(), ": Ticket Nr. " + t.getId()));
    }

    private static Baustein.Karte karteKunde(Ticket t) {
        var merkmale = new ArrayList<String>();
        merkmale.add("Art: " + t.getTyp().getBezeichnung());
        if (t.getReservierung() != null) {
            merkmale.add("Reservierung #" + t.getReservierung().getId()
                    + (t.getMaschine() != null ? " · " + t.getMaschine().getBezeichnung() : ""));
        }
        merkmale.add("Status: " + t.getStatus().getKundenBezeichnung());
        return new Baustein.Karte("Anliegen Nr. " + t.getId() + " · " + t.getBetreff(), merkmale, null, null,
                new Baustein.Verweis("Anliegen öffnen", "/tickets/" + t.getId(), ": Anliegen Nr. " + t.getId()));
    }
}
