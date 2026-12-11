package de.projektarbeit.maschinenverleih.web;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Stellt jeder Seite den angemeldeten Benutzer als "aktuellerBenutzer" bereit ({@code null} = nicht angemeldet).
 * Ersetzt thymeleaf-extras-springsecurity: Das Layout blendet damit Menuepunkte und Knoepfe passend zu den
 * Berechtigungen ein, z. B. {@code th:if="${aktuellerBenutzer.darf('STAMMDATEN_BEARBEITEN')}"}.
 * Wichtig: Das Ausblenden ist nur Komfort - erzwungen werden die Rechte serverseitig (SecurityConfig,
 * ZugriffsPruefung, @PreAuthorize).
 */
@ControllerAdvice
public class AktuellerBenutzerAdvice {

    /**
     * Was die Oberflaeche ueber den angemeldeten Benutzer wissen muss - kein Passwort, kein Hash.
     *
     * @param rolle       Anzeigename der Rolle, z. B. "Sachbearbeitung"
     * @param mitarbeiter sieht die Reservierungen aller Kunden (Administrator, Sachbearbeitung, Buchhaltung)
     * @param kunde       Kundensicht: nur eigene Daten
     * @param rechte      Namen der Berechtigungen, z. B. "STAMMDATEN_LESEN"
     */
    public record AktuellerBenutzer(String benutzername, String rolle, boolean mitarbeiter, boolean kunde,
            Set<String> rechte) {

        /** Hat der Benutzer diese Berechtigung? Unbekannte Namen ergeben {@code false}. */
        public boolean darf(String berechtigung) {
            return rechte.contains(berechtigung);
        }

        /** Darf suchen und reservieren (fuer alle Kunden oder nur fuer sich selbst)? Die Buchhaltung nicht. */
        public boolean darfReservieren() {
            return darf(Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN.name()) || darf(Berechtigung.RESERVIERUNGEN_EIGENE.name());
        }
    }

    @ModelAttribute("aktuellerBenutzer")
    public AktuellerBenutzer aktuellerBenutzerAttribut() {
        return aktuellerBenutzer();
    }

    /** Auch fuer Fehlerseiten, die ohne @ModelAttribute-Methoden entstehen (WebFehlerHandler). */
    public static AktuellerBenutzer aktuellerBenutzer() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        Set<String> rechte = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(recht -> recht != null)
                .collect(Collectors.toUnmodifiableSet());
        Rolle rolle = rechte.stream()
                .filter(recht -> recht.startsWith("ROLE_"))
                .map(recht -> rolleOderNull(recht.substring("ROLE_".length())))
                .filter(r -> r != null)
                .findFirst()
                .orElse(null);
        return new AktuellerBenutzer(auth.getName(), rolle == null ? null : rolle.getBezeichnung(),
                rechte.contains(Berechtigung.RESERVIERUNGEN_ALLE_LESEN.name()),
                rechte.contains(Berechtigung.RESERVIERUNGEN_EIGENE.name()), rechte);
    }

    private static Rolle rolleOderNull(String name) {
        try {
            return Rolle.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
