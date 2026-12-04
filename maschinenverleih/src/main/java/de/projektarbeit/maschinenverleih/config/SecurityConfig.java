package de.projektarbeit.maschinenverleih.config;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.SessionLimit;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import de.projektarbeit.maschinenverleih.security.BenutzerDetailsService;
import de.projektarbeit.maschinenverleih.security.CsrfCookieFilter;
import de.projektarbeit.maschinenverleih.security.ZugriffVerweigertHandler;

/**
 * Anmeldung (Ticket 1 zu US 8) und Rollen (Ticket 2 zu US 8).
 * <ul>
 *   <li>Alle Seiten und die REST-API nur nach Anmeldung, CSRF-Schutz fuer alle Formulare, HTTPS auf dem Server.</li>
 *   <li>Welche Rolle welchen Bereich aufrufen darf, steht unten in authorizeHttpRequests - serverseitig erzwungen,
 *       nicht nur im HTML ausgeblendet. Welche einzelnen Datensaetze ein Kunde sehen darf, prueft
 *       ZugriffsPruefung in den Controllern.</li>
 *   <li>Jede Ablehnung (403) geht durch den ZugriffVerweigertHandler: Audit-Eintrag + Fehlerseite bzw. JSON.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity // erlaubt zusaetzlich @PreAuthorize an Services (z. B. BenutzerVerwaltungService)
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

    /** Merkt sich alle angemeldeten Sitzungen - damit lassen sie sich bei Deaktivierung/Rollenwechsel beenden. */
    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Meldet beendete Sitzungen (Abmelden, Zeitablauf) an das SessionRegistry, damit es nicht volllaeuft. */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ZugriffVerweigertHandler zugriffVerweigertHandler,
            SessionRegistry sessionRegistry,
            @Value("${app.security.https-erzwingen:false}") boolean httpsErzwingen) throws Exception {
        http
                // Rechte-Matrix (Ticket 2). Die erste passende Regel gilt - deshalb von speziell nach allgemein.
                .authorizeHttpRequests(regeln -> regeln
                        // Impressum muss ohne Anmeldung erreichbar sein (Anbieterkennzeichnung, § 5 DDG)
                        .requestMatchers("/anmelden", "/impressum", "/css/**", "/js/**", "/img/**", "/favicon.svg", "/error")
                        .permitAll()
                        // REST-API und Swagger/OpenAPI nur fuer die Verwaltung
                        .requestMatchers("/api/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .hasRole("VERWALTUNG")
                        // Stammdaten, Importe, Excel-Vorlagen und Benutzerverwaltung nur fuer die Verwaltung
                        .requestMatchers("/maschinen/**", "/kunden/**", "/benutzer/**", "/vorlagen/**")
                        .hasRole("VERWALTUNG")
                        // Eigene Kundendaten nur fuer Kunden (die Verwaltung hat keinen Kundenbezug)
                        .requestMatchers("/meine-daten").hasRole("KUNDE")
                        // Startseite, Suche, Reservieren, Reservierungen, Passwort aendern: beide Rollen.
                        // Welche Reservierungen ein Kunde sieht, prueft ZugriffsPruefung im Controller.
                        .anyRequest().hasAnyRole("VERWALTUNG", "KUNDE"))
                // Angemeldet, aber nicht berechtigt -> 403 + Audit-Eintrag (nicht angemeldet -> Anmeldeseite)
                .exceptionHandling(fehler -> fehler.accessDeniedHandler(zugriffVerweigertHandler))
                // Beliebig viele Sitzungen je Benutzer, aber alle im SessionRegistry: Eine beendete Sitzung
                // (SitzungsVerwaltung) fuehrt bei der naechsten Anfrage zur Anmeldeseite
                .sessionManagement(sitzungen -> sitzungen.sessionConcurrency(gleichzeitig -> gleichzeitig
                        .maximumSessions(SessionLimit.UNLIMITED)
                        .sessionRegistry(sessionRegistry)
                        .expiredUrl("/anmelden?abgelaufen")))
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
