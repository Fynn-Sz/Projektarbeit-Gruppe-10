package de.projektarbeit.maschinenverleih.security;

import java.util.Objects;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.TicketTyp;

/**
 * Objektschutz: Wer darf auf WELCHEN einzelnen Datensatz zugreifen?
 * Die Bereiche (z. B. /maschinen nur mit STAMMDATEN_LESEN) regelt SecurityConfig; hier geht es um einzelne
 * Datensaetze innerhalb erlaubter Bereiche - Schutz gegen das Ausprobieren fremder IDs (IDOR).
 * <ul>
 *   <li>Mitarbeiter mit RESERVIERUNGEN_ALLE_LESEN (Administrator, Sachbearbeitung, Buchhaltung) sehen alle
 *       Reservierungen; aendern/buchen duerfen nur die mit RESERVIERUNGEN_ALLE_BEARBEITEN.</li>
 *   <li>Ein Kunde (RESERVIERUNGEN_EIGENE) sieht und aendert nur Datensaetze seines eigenen Kunden.</li>
 * </ul>
 * Jede Ablehnung wirft eine AccessDeniedException und landet damit im {@link ZugriffVerweigertHandler}
 * (403 + Audit-Eintrag).
 */
@Component
public class ZugriffsPruefung {

    /** Hat der angemeldete Benutzer diese Berechtigung (ueber seine Rolle)? */
    public boolean hat(Berechtigung berechtigung) {
        Authentication auth = angemeldet();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> berechtigung.name().equals(a.getAuthority()));
    }

    /** Sieht die Reservierungen aller Kunden (Administrator, Sachbearbeitung, Buchhaltung)? */
    public boolean siehtAlleReservierungen() {
        return hat(Berechtigung.RESERVIERUNGEN_ALLE_LESEN);
    }

    /** Darf fuer jeden Kunden reservieren und jede Reservierung stornieren (Administrator, Sachbearbeitung)? */
    public boolean bearbeitetAlleReservierungen() {
        return hat(Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN);
    }

    /** Kundenkonto: nur eigene Reservierungen. */
    public boolean istKunde() {
        return hat(Berechtigung.RESERVIERUNGEN_EIGENE);
    }

    /**
     * Kunden-ID des angemeldeten Kunden. Liefert NIE {@code null} - die Services werten {@code null} als
     * "alle Kunden" aus. Ohne Kundenbezug wird der Zugriff verweigert.
     */
    public long eigeneKundeId() {
        Long kundeId = kundeIdOderNull();
        if (!istKunde() || kundeId == null) {
            throw new AccessDeniedException("Kein Kundenkonto - keine eigenen Kundendaten vorhanden");
        }
        return kundeId;
    }

    /**
     * Darf der angemeldete Benutzer einen Datensatz dieses Kunden ANSEHEN?
     * Mitarbeiter mit RESERVIERUNGEN_ALLE_LESEN: immer. Kunde: nur eigene. Sonst {@link FremderDatensatzException}.
     *
     * @param zielKundeId Kunde, dem der Datensatz gehoert
     * @param tabelle     fuer das Audit-Log, z. B. "reservierung"
     * @param datensatzId fuer das Audit-Log, z. B. die Reservierungsnummer
     */
    public void pruefeLesezugriff(Long zielKundeId, String tabelle, Long datensatzId) {
        if (siehtAlleReservierungen() || istEigener(zielKundeId)) {
            return;
        }
        throw new FremderDatensatzException(tabelle, datensatzId);
    }

    /**
     * Darf der angemeldete Benutzer einen Datensatz dieses Kunden AENDERN (z. B. stornieren)?
     * Mitarbeiter mit RESERVIERUNGEN_ALLE_BEARBEITEN: immer. Kunde: nur eigene. Die Buchhaltung sieht zwar
     * alles, aendert aber nichts - auch nicht, wenn sie die Anfrage von Hand zusammenbaut.
     */
    public void pruefeSchreibzugriff(Long zielKundeId, String tabelle, Long datensatzId) {
        if (bearbeitetAlleReservierungen() || istEigener(zielKundeId)) {
            return;
        }
        throw new FremderDatensatzException(tabelle, datensatzId);
    }

    /**
     * Reservierungsliste: Mitarbeiter mit RESERVIERUNGEN_ALLE_LESEN bekommen den angefragten Kunden zurueck
     * ({@code null} = alle), ein Kunde immer sich selbst. Fremde Kunden-ID eines Kunden -> 403 + Audit.
     */
    public Long kundeFuerListe(Long angefragteKundeId) {
        return siehtAlleReservierungen() ? angefragteKundeId : nurEigenerKunde(angefragteKundeId);
    }

    /**
     * Reservieren: Mitarbeiter mit RESERVIERUNGEN_ALLE_BEARBEITEN buchen fuer den gewaehlten Kunden
     * ({@code null} = noch keiner gewaehlt), ein Kunde immer fuer sich selbst. Schickt ein Kunde die ID eines
     * ANDEREN Kunden mit, wird das abgelehnt (403 + Audit).
     */
    public Long kundeFuerBuchung(Long angefragteKundeId) {
        return bearbeitetAlleReservierungen() ? angefragteKundeId : nurEigenerKunde(angefragteKundeId);
    }

    // ---------- Ticketsystem (US 17) ----------

    /** Sieht alle Tickets und internen Vorgaenge (Administrator, Sachbearbeitung - nicht Buchhaltung)? */
    public boolean siehtAlleTickets() {
        return hat(Berechtigung.TICKETS_ALLE_LESEN);
    }

    /** Darf alle Tickets bearbeiten und interne Vorgaenge anlegen (Administrator, Sachbearbeitung)? */
    public boolean bearbeitetAlleTickets() {
        return hat(Berechtigung.TICKETS_ALLE_BEARBEITEN);
    }

    /** Darf eigene Anliegen melden, ansehen und beantworten (Kunde)? */
    public boolean hatEigeneTickets() {
        return hat(Berechtigung.TICKETS_EIGENE);
    }

    /**
     * Darf der angemeldete Benutzer dieses Ticket ANSEHEN?
     * Mitarbeiter mit TICKETS_ALLE_LESEN: immer. Kunde mit TICKETS_EIGENE: nur wenn {@code ticketKundeId}
     * seine eigene Kunden-ID ist. Ein Ticket ohne Kunde (Werkstattauftrag) sehen nur Mitarbeiter.
     */
    public void pruefeTicketLesezugriff(Long ticketKundeId, Long ticketId) {
        if (siehtAlleTickets() || istEigenesTicket(ticketKundeId)) {
            return;
        }
        throw new FremderDatensatzException("ticket", ticketId);
    }

    /**
     * Darf der angemeldete Benutzer auf dieses Ticket ANTWORTEN oder es WIEDER OEFFNEN?
     * Mitarbeiter mit TICKETS_ALLE_BEARBEITEN: immer. Kunde mit TICKETS_EIGENE: nur eigenes Ticket.
     */
    public void pruefeTicketSchreibzugriff(Long ticketKundeId, Long ticketId) {
        if (bearbeitetAlleTickets() || istEigenesTicket(ticketKundeId)) {
            return;
        }
        throw new FremderDatensatzException("ticket", ticketId);
    }

    /**
     * Kunde beim Anlegen eines Tickets: Mitarbeiter mit TICKETS_ALLE_BEARBEITEN waehlen den Kunden,
     * ein Kunde ist immer er selbst. Eine mitgeschickte fremde Kunden-ID ergibt 403 mit Audit.
     */
    public Long kundeFuerTicket(Long angefragteKundeId) {
        if (bearbeitetAlleTickets()) {
            return angefragteKundeId;
        }
        if (!hatEigeneTickets()) {
            throw new AccessDeniedException("Keine Berechtigung zum Anlegen von Tickets");
        }
        return nurEigenerKunde(angefragteKundeId);
    }

    /** Interne Vorgangsarten (RUECKGABE, WERKSTATT) sind ausschliesslich Mitarbeitern erlaubt (sonst 403 + Audit). */
    public void pruefeTicketTypErlaubt(TicketTyp typ) {
        if (typ != null && typ.nurIntern() && !bearbeitetAlleTickets()) {
            throw new AccessDeniedException("Interne Vorgangsarten sind nur für Mitarbeiter erlaubt");
        }
    }

    /** Eine vorausgefuellte oder abgeschickte Reservierung eines fremden Kunden ergibt bei Kunden 403 mit Audit. */
    public void pruefeTicketReservierung(Long reservierungKundeId, Long reservierungId) {
        if (bearbeitetAlleTickets()) {
            return;
        }
        if (!istEigenesTicket(reservierungKundeId)) {
            throw new FremderDatensatzException("reservierung", reservierungId);
        }
    }

    private boolean istEigenesTicket(Long zielKundeId) {
        Long eigene = kundeIdOderNull();
        return hatEigeneTickets() && eigene != null && Objects.equals(eigene, zielKundeId);
    }

    private Long nurEigenerKunde(Long angefragteKundeId) {
        long eigene = eigeneKundeId();
        if (angefragteKundeId != null && angefragteKundeId != eigene) {
            throw new FremderDatensatzException("kunde", angefragteKundeId);
        }
        return eigene;
    }

    private boolean istEigener(Long zielKundeId) {
        Long eigene = kundeIdOderNull();
        return istKunde() && eigene != null && Objects.equals(eigene, zielKundeId);
    }

    private static Long kundeIdOderNull() {
        Authentication auth = angemeldet();
        return auth != null && auth.getPrincipal() instanceof AngemeldeterBenutzer benutzer ? benutzer.getKundeId() : null;
    }

    private static Authentication angemeldet() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return auth;
    }
}
