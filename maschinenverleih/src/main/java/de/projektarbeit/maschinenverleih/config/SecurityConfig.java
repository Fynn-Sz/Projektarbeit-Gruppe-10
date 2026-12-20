package de.projektarbeit.maschinenverleih.config;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.API_NUTZEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.BENUTZER_VERWALTEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.CHAT_PFLEGEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.EIGENE_KUNDENDATEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.HISTORIE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_ALLE_LESEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.TICKETS_EIGENE;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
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
 * Anmeldung (Ticket 1 zu US 8) und Rollensystem (Ticket 2 zu US 8): Administrator, Sachbearbeitung,
 * Buchhaltung, Kunde - jeweils mit festen Berechtigungen (siehe Rolle, Berechtigung).
 * <ul>
 *   <li>Alle Seiten und die REST-API nur nach Anmeldung, CSRF-Schutz fuer alle Formulare, HTTPS auf dem Server.</li>
 *   <li>Welche Rolle welchen Bereich aufrufen darf, steht unten in authorizeHttpRequests - serverseitig erzwungen,
 *       nicht nur im HTML ausgeblendet. Welche einzelnen Datensaetze ein Kunde sehen darf, prueft
 *       ZugriffsPruefung in den Controllern.</li>
 *   <li>Jede Ablehnung (403) geht durch den ZugriffVerweigertHandler: Audit-Eintrag + Fehlerseite bzw. JSON.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity // erlaubt zusaetzlich @PreAuthorize an Services (z. B. BenutzerVerwaltungService, AbrechnungService)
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
                // Rechte-Matrix. Geprueft werden Berechtigungen, nicht Rollen - welche Rolle welche Berechtigung
                // hat, steht im Enum Rolle. Die erste passende Regel gilt - deshalb von speziell nach allgemein.
                .authorizeHttpRequests(regeln -> regeln
                        // Impressum (§ 5 DDG) und Datenschutzerklaerung (Art. 13 DSGVO) muessen ohne Anmeldung
                        // erreichbar sein - spaetestens auf der Anmeldeseite werden Daten erhoben
                        .requestMatchers("/anmelden", "/impressum", "/datenschutz", "/css/**", "/js/**", "/img/**", "/favicon.svg", "/error")
                        .permitAll()
                        // REST-API und Swagger/OpenAPI: nur Administrator
                        .requestMatchers("/api/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .hasAuthority(API_NUTZEN.name())
                        // Benutzer- und Rollenverwaltung: nur Administrator
                        .requestMatchers("/benutzer/**").hasAuthority(BENUTZER_VERWALTEN.name())
                        // Abrechnungsexport: Administrator und Buchhaltung
                        .requestMatchers("/abrechnung/**").hasAuthority(ABRECHNUNG_EXPORTIEREN.name())
                        // Auswertung aus dem Hilfe-Assistenten (Excel): wer alle Reservierungen sieht. Den Umsatz
                        // enthaelt sie nur mit ABRECHNUNG_EXPORTIEREN - das prueft der AuswertungService.
                        .requestMatchers("/auswertung/**").hasAuthority(RESERVIERUNGEN_ALLE_LESEN.name())
                        // Hilfe-Assistent pflegen (FAQ, eigene Begriffe, Hinweise): Administrator und Sachbearbeitung
                        .requestMatchers("/assistent/**").hasAuthority(CHAT_PFLEGEN.name())
                        // Aenderungshistorie (Audit-Trail) einzelner Maschinen: Administrator und Sachbearbeitung
                        .requestMatchers("/maschinen/*/historie").hasAuthority(HISTORIE_LESEN.name())
                        // Maschinen- und Kundenliste nur ANSEHEN: auch die Buchhaltung
                        .requestMatchers(HttpMethod.GET, "/maschinen", "/kunden").hasAuthority(STAMMDATEN_LESEN.name())
                        // Alles andere an den Stammdaten (anlegen, aendern, loeschen, importieren, Vorlagen):
                        // Administrator und Sachbearbeitung
                        .requestMatchers("/maschinen/**", "/kunden/**", "/vorlagen/**")
                        .hasAuthority(STAMMDATEN_BEARBEITEN.name())
                        // Eigene Kundendaten nur fuer Kunden (Mitarbeiter haben keinen Kundenbezug)
                        .requestMatchers("/meine-daten").hasAuthority(EIGENE_KUNDENDATEN.name())
                        // Suchen, Reservieren und Stornieren: wer fuer alle buchen darf, und Kunden (nur fuer sich).
                        // Nicht die Buchhaltung - sie aendert keine Daten.
                        .requestMatchers("/suche", "/reservieren")
                        .hasAnyAuthority(RESERVIERUNGEN_ALLE_BEARBEITEN.name(), RESERVIERUNGEN_EIGENE.name())
                        // Kundenanfragen bestaetigen oder ablehnen: Administrator und Sachbearbeitung
                        .requestMatchers(HttpMethod.POST, "/reservierungen/*/bestaetigen", "/reservierungen/*/ablehnen")
                        .hasAuthority(RESERVIERUNGEN_FREIGEBEN.name())
                        .requestMatchers(HttpMethod.POST, "/reservierungen/*/stornieren")
                        .hasAnyAuthority(RESERVIERUNGEN_ALLE_BEARBEITEN.name(), RESERVIERUNGEN_EIGENE.name())
                        // Reservierungen ansehen: alle Mitarbeiter (alle Kunden), Kunden (nur eigene).
                        // Welche einzelnen Reservierungen ein Kunde sieht, prueft ZugriffsPruefung im Controller.
                        .requestMatchers("/reservierungen/**")
                        .hasAnyAuthority(RESERVIERUNGEN_ALLE_LESEN.name(), RESERVIERUNGEN_EIGENE.name())
                        // Ticketsystem (US 17): Buchhaltung hat keinen Zugriff; Mitarbeiter-Aktionen zuerst
                        .requestMatchers(HttpMethod.POST, "/tickets/*/notiz", "/tickets/*/uebernehmen",
                                "/tickets/*/zuweisen", "/tickets/*/prioritaet", "/tickets/*/loesen",
                                "/tickets/*/schliessen")
                        .hasAuthority(TICKETS_ALLE_BEARBEITEN.name())
                        .requestMatchers("/tickets/neu")
                        .hasAnyAuthority(TICKETS_ALLE_BEARBEITEN.name(), TICKETS_EIGENE.name())
                        .requestMatchers(HttpMethod.POST, "/tickets", "/tickets/*/antwort", "/tickets/*/wiedereroeffnen")
                        .hasAnyAuthority(TICKETS_ALLE_BEARBEITEN.name(), TICKETS_EIGENE.name())
                        .requestMatchers("/tickets/**")
                        .hasAnyAuthority(TICKETS_ALLE_LESEN.name(), TICKETS_EIGENE.name())
                        // Hilfe-Assistent: jeder Angemeldete, nie ohne Anmeldung. Was er darin darf (z. B. die
                        // Maschinensuche), prueft der ChatService mit denselben Berechtigungen wie oben.
                        .requestMatchers("/chat/**").authenticated()
                        // Bleibt fuer jeden Angemeldeten: Startseite (Inhalt je Rolle) und eigenes Passwort aendern.
                        // Unbekannte Adressen ergeben fuer Angemeldete weiter 404 statt 403 (kein Audit-Rauschen).
                        .anyRequest().authenticated())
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
