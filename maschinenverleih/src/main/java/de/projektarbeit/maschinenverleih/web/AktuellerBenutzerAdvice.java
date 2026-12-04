package de.projektarbeit.maschinenverleih.web;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Stellt jeder Seite den angemeldeten Benutzer als "aktuellerBenutzer" bereit ({@code null} = nicht angemeldet).
 * Ersetzt thymeleaf-extras-springsecurity: Das Layout blendet damit die Navigation passend zur Rolle ein.
 * Wichtig: Das Ausblenden ist nur Komfort - erzwungen werden die Rechte serverseitig (SecurityConfig,
 * ZugriffsPruefung).
 */
@ControllerAdvice
public class AktuellerBenutzerAdvice {

    /**
     * Was die Oberflaeche ueber den angemeldeten Benutzer wissen muss - kein Passwort, kein Hash.
     *
     * @param rolle      Anzeigename der Rolle, z. B. "Verwaltung"
     * @param verwaltung Rolle VERWALTUNG (volle Navigation)
     * @param kunde      Rolle KUNDE (Kundensicht: nur eigene Daten)
     */
    public record AktuellerBenutzer(String benutzername, String rolle, boolean verwaltung, boolean kunde) {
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
        Rolle rolle = auth.getAuthorities().stream()
                .map(recht -> recht.getAuthority())
                .filter(recht -> recht != null && recht.startsWith("ROLE_"))
                .map(recht -> rolleOderNull(recht.substring("ROLE_".length())))
                .filter(r -> r != null)
                .findFirst()
                .orElse(null);
        return new AktuellerBenutzer(auth.getName(), rolle == null ? null : rolle.getBezeichnung(),
                rolle == Rolle.VERWALTUNG, rolle == Rolle.KUNDE);
    }

    private static Rolle rolleOderNull(String name) {
        try {
            return Rolle.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
