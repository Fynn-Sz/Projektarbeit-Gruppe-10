package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.TicketTyp;

/**
 * Verweist auf das Meldeformular fuer Anliegen bzw. Tickets (US 17, Teil F).
 * Grundsatz des Hilfe-Assistenten: Er legt selbst nichts an und speichert nichts, sondern verlinkt auf die
 * vorausgefuellten Formulare (mit {@code kanal=ASSISTENT} bei Kunden).
 */
@Component
public class TicketMeldenHandler implements ChatHandler {

    @Override
    public ChatAktion aktion() {
        return ChatAktion.TICKET_MELDEN;
    }

    @Override
    public String bezeichnung() {
        return "Anliegen melden";
    }

    @Override
    public Set<Berechtigung> berechtigungen() {
        return Set.of(TICKETS_EIGENE, TICKETS_ALLE_BEARBEITEN);
    }

    @Override
    public ChatAntwort beantworte(ChatKontext kontext) {
        ChatBenutzer benutzer = kontext.benutzer();
        if (benutzer.bearbeitetAlleTickets()) {
            return new ChatAntwort(
                    List.of(
                            new Baustein.Text(List.of(
                                    "Ich lege selbst nichts an – über diese Seite erfassen Sie ein Ticket oder einen internen Vorgang:")),
                            new Baustein.Links(List.of(new Baustein.Verweis("Ticket anlegen", "/tickets/neu")))),
                    List.of(
                            new Vorschlag("Offene Tickets", ChatAktion.TICKETS),
                            new Vorschlag("Offene Anfragen", ChatAktion.OFFENE_ANFRAGEN),
                            new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
        }

        List<Baustein.Verweis> verweise = TicketTyp.kundenTypen().stream()
                .map(t -> new Baustein.Verweis(t.getFormularTitel(),
                        "/tickets/neu?typ=" + t.name() + "&kanal=ASSISTENT"))
                .toList();
        return new ChatAntwort(
                List.of(
                        new Baustein.Text(List.of("Ich lege selbst nichts an – über diese Links melden Sie Ihr Anliegen:")),
                        new Baustein.Links(verweise)),
                List.of(
                        new Vorschlag("Meine Anliegen", ChatAktion.TICKETS),
                        new Vorschlag("Meine Reservierungen", ChatAktion.RESERVIERUNGEN),
                        new Vorschlag("Alle Themen", ChatAktion.THEMEN)));
    }
}
