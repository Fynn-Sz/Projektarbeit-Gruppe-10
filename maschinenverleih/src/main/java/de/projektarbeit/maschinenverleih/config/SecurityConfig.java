package de.projektarbeit.maschinenverleih.config;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;

import de.projektarbeit.maschinenverleih.security.BenutzerDetailsService;
import de.projektarbeit.maschinenverleih.security.CsrfCookieFilter;

/**
 * Anmeldung (Ticket 1 zu US 8): Alle Seiten und die REST-API nur nach Anmeldung,
 * CSRF-Schutz fuer alle Formulare, HTTPS auf dem Server.
 * Welche Rolle was darf, folgt in Ticket 2.
 */
@Configuration
public class SecurityConfig {

    // Der Gesundheitscheck im Deploy fragt die App direkt auf dem Server ab (http://127.0.0.1:8080/)
    private static final Set<String> LOKALE_HOSTS = Set.of("127.0.0.1", "localhost", "::1", "[::1]");

    // BCrypt mit Kostenfaktor 12 (2^12 Runden, ca. 0,2-0,3 s je Pruefung - bremst das Durchprobieren)
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    // hideUserNotFoundExceptions bleibt aktiv: Unbekannte Namen werden wie falsche Passwoerter behandelt,
    // inklusive Pruefung gegen einen Dummy-Hash (gleiche Antwortzeit, kein Ausspaehen von Benutzernamen).
    // Als Bean ist der Provider im globalen AuthenticationManager, den die Filterkette nutzt - deshalb
    // wird er dort NICHT noch einmal eingetragen (sonst wuerde ein falsches Passwort zweimal geprueft).
    @Bean
    public DaoAuthenticationProvider authenticationProvider(BenutzerDetailsService benutzerDetailsService,
            PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(benutzerDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Value("${app.security.https-erzwingen:false}") boolean httpsErzwingen) throws Exception {
        http
                .authorizeHttpRequests(regeln -> regeln
                        .requestMatchers("/anmelden", "/css/**", "/js/**", "/img/**", "/favicon.svg", "/error")
                        .permitAll()
                        .anyRequest().authenticated())
                .formLogin(anmeldung -> anmeldung
                        .loginPage("/anmelden")
                        .loginProcessingUrl("/anmelden")
                        .usernameParameter("benutzername")
                        .passwordParameter("passwort")
                        .defaultSuccessUrl("/", false)
                        // jeder Fehler (falsches Passwort, unbekannt, gesperrt, deaktiviert) -> dieselbe Meldung
                        .failureUrl("/anmelden?fehler")
                        .permitAll())
                .logout(abmeldung -> abmeldung
                        .logoutUrl("/abmelden") // nur per POST mit CSRF-Token
                        .logoutSuccessUrl("/anmelden?abgemeldet")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll())
                // CSRF bleibt aktiv. Thymeleaf fuegt das Token in jedes <form th:action ...> ein;
                // die Swagger-Oberflaeche schickt es aus dem Cookie XSRF-TOKEN als Header X-XSRF-TOKEN mit.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository()))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);

        if (httpsErzwingen) {
            // Hinter nginx: Kommt eine Anfrage von aussen ueber http, auf https umleiten.
            // Nicht fuer den Gesundheitscheck auf dem Server selbst (Host 127.0.0.1, ohne TLS).
            http.redirectToHttps(https -> https.requestMatchers(
                    anfrage -> !LOKALE_HOSTS.contains(anfrage.getServerName())));
            // Browser merkt sich ein Jahr lang: diese Seite nur ueber https (nur fuer die Hauptdomain)
            http.headers(kopfzeilen -> kopfzeilen.httpStrictTransportSecurity(hsts -> hsts
                    .maxAgeInSeconds(31_536_000)
                    .includeSubDomains(false)));
        }
        return http.build();
    }

    private static CookieCsrfTokenRepository csrfTokenRepository() {
        // Das Cookie muss fuer JavaScript lesbar sein (Swagger), das ist beim CSRF-Token unbedenklich
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
        return repository;
    }
}
