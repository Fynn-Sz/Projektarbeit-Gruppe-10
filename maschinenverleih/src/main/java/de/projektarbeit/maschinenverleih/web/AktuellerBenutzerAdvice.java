package de.projektarbeit.maschinenverleih.web;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Stellt jeder Seite den angemeldeten Benutzer als "aktuellerBenutzer" bereit ({@code null} = nicht angemeldet).
 * Ersetzt thymeleaf-extras-springsecurity: Das Layout blendet damit Navigation, "Passwort ändern" und "Abmelden" ein.
 */
@ControllerAdvice
public class AktuellerBenutzerAdvice {

    /** Was die Oberflaeche ueber den angemeldeten Benutzer wissen muss - kein Passwort, kein Hash. */
    public record AktuellerBenutzer(String benutzername, String rolle) {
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
        String rolle = auth.getAuthorities().stream()
                .map(recht -> recht.getAuthority())
                .filter(recht -> recht.startsWith("ROLE_"))
                .map(recht -> recht.substring("ROLE_".length()))
                .map(name -> {
                    try {
                        return Rolle.valueOf(name).getBezeichnung();
                    } catch (IllegalArgumentException e) {
                        return name;
                    }
                })
                .findFirst()
                .orElse(null);
        return new AktuellerBenutzer(auth.getName(), rolle);
    }
}
