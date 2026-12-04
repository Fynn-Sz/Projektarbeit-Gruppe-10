package de.projektarbeit.maschinenverleih.security;

import java.util.Objects;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Objektschutz (Ticket 2 zu US 8): Ein Kunde sieht und aendert nur Datensaetze, die zu seinem Kunden gehoeren.
 * Die Bereiche (z. B. /maschinen nur fuer die Verwaltung) regelt SecurityConfig; hier geht es um einzelne
 * Datensaetze innerhalb erlaubter Bereiche - Schutz gegen das Ausprobieren fremder IDs (IDOR).
 * Jede Ablehnung wirft eine AccessDeniedException und landet damit im {@link ZugriffVerweigertHandler}
 * (403 + Audit-Eintrag).
 */
@Component
public class ZugriffsPruefung {

    private static final String ROLLE_VERWALTUNG = "ROLE_" + Rolle.VERWALTUNG.name();
    private static final String ROLLE_KUNDE = "ROLE_" + Rolle.KUNDE.name();

    /** Angemeldet mit der Rolle VERWALTUNG? */
    public boolean istVerwaltung() {
        return hatRecht(ROLLE_VERWALTUNG);
    }

    /** Angemeldet mit der Rolle KUNDE? */
    public boolean istKunde() {
        return hatRecht(ROLLE_KUNDE);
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
     * Darf der angemeldete Benutzer auf einen Datensatz dieses Kunden zugreifen?
     * Verwaltung: immer. Kunde: nur auf eigene Datensaetze. Sonst {@link FremderDatensatzException}.
     *
     * @param zielKundeId Kunde, dem der Datensatz gehoert
     * @param tabelle     fuer das Audit-Log, z. B. "reservierung"
     * @param datensatzId fuer das Audit-Log, z. B. die Reservierungsnummer
     */
    public void pruefeKundenZugriff(Long zielKundeId, String tabelle, Long datensatzId) {
        if (istVerwaltung()) {
            return;
        }
        Long eigene = kundeIdOderNull();
        if (istKunde() && eigene != null && Objects.equals(eigene, zielKundeId)) {
            return;
        }
        throw new FremderDatensatzException(tabelle, datensatzId);
    }

    /**
     * Fuer Seiten, auf denen ein Kunde gewaehlt werden kann (Reservieren, Reservierungsliste):
     * Verwaltung bekommt den angefragten Kunden zurueck (auch {@code null} = keiner gewaehlt), ein Kunde immer
     * sich selbst. Schickt ein Kunde die ID eines ANDEREN Kunden mit, wird das abgelehnt (403 + Audit).
     */
    public Long kundeFuerAnfrage(Long angefragteKundeId) {
        if (istVerwaltung()) {
            return angefragteKundeId;
        }
        long eigene = eigeneKundeId();
        if (angefragteKundeId != null && angefragteKundeId != eigene) {
            throw new FremderDatensatzException("kunde", angefragteKundeId);
        }
        return eigene;
    }

    private static Long kundeIdOderNull() {
        Authentication auth = angemeldet();
        return auth != null && auth.getPrincipal() instanceof AngemeldeterBenutzer benutzer ? benutzer.getKundeId() : null;
    }

    private static boolean hatRecht(String recht) {
        Authentication auth = angemeldet();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> recht.equals(a.getAuthority()));
    }

    private static Authentication angemeldet() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return auth;
    }
}
