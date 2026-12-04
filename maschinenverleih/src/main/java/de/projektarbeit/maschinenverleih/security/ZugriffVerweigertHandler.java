package de.projektarbeit.maschinenverleih.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Die EINE zentrale Stelle fuer "Zugriff verweigert" (HTTP 403) - fuer alle Ablehnungen:
 * <ul>
 *   <li>URL-Regeln der SecurityConfig (z. B. ein Kunde ruft /maschinen auf),</li>
 *   <li>Objektpruefungen in den Controllern ({@link FremderDatensatzException}, z. B. fremde Reservierung),</li>
 *   <li>Methodenschutz (@PreAuthorize) und ungueltige CSRF-Tokens.</li>
 * </ul>
 * Jede Ablehnung eines angemeldeten Benutzers wird als ZUGRIFF_VERWEIGERT ins Audit-Log geschrieben
 * (wer, wann, welcher Bereich/Datensatz). So gibt es weder doppelte Eintraege noch vergessene Endpunkte.
 * Antwort: REST-API als Problem Details (RFC 9457), Webseiten als Fehlerseite error.html.
 */
@Component
public class ZugriffVerweigertHandler implements AccessDeniedHandler {

    static final String MELDUNG = "Zugriff verweigert – Sie haben keine Berechtigung für diesen Bereich oder Datensatz.";
    static final String MELDUNG_CSRF = "Das Formular ist abgelaufen oder ungültig. Bitte laden Sie die Seite neu "
            + "und versuchen Sie es noch einmal.";

    private static final Logger LOG = LoggerFactory.getLogger(ZugriffVerweigertHandler.class);

    private final AuditService auditService;
    private final JsonMapper jsonMapper;

    public ZugriffVerweigertHandler(AuditService auditService, JsonMapper jsonMapper) {
        this.auditService = auditService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        String pfad = pfad(request);
        protokolliere(request.getMethod(), pfad, ex);
        if (response.isCommitted()) {
            return;
        }
        String meldung = ex instanceof CsrfException ? MELDUNG_CSRF : MELDUNG;
        if (istApi(pfad)) {
            schreibeProblemDetail(response, meldung, pfad);
        } else {
            // Die Fehlerseite (error.html ueber /error) zeigt "grund" unter der Ueberschrift an
            request.setAttribute("grund", meldung);
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
        }
    }

    /**
     * Nur fuer angemeldete Benutzer: Ungueltige CSRF-Tokens kann auch jemand ohne Anmeldung ausloesen -
     * solche Anfragen sollen nicht beliebig viele Eintraege in die Datenbank schreiben koennen.
     */
    private void protokolliere(String methode, String pfad, AccessDeniedException ex) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return;
        }
        String tabelle;
        Long datensatzId;
        String grund;
        if (ex instanceof FremderDatensatzException fremd) {
            tabelle = fremd.getTabelle();
            datensatzId = fremd.getDatensatzId();
            grund = fremd.getMessage();
        } else {
            tabelle = bereich(pfad);
            datensatzId = null;
            grund = ex instanceof CsrfException ? "CSRF-Token fehlt oder ist ungültig" : "Keine Berechtigung für diesen Bereich";
        }
        String details = methode + " " + pfad + " – " + grund + " (Rolle: " + rollen(auth) + ")";
        try {
            auditService.protokolliereZugriffVerweigert(auth.getName(), tabelle, datensatzId, details);
        } catch (RuntimeException e) {
            // Die Ablehnung selbst darf daran nicht scheitern - der Benutzer bekommt trotzdem 403
            LOG.error("Verweigerter Zugriff konnte nicht im Audit-Log gespeichert werden ({} {})", methode, pfad, e);
        }
        LOG.info("Zugriff verweigert: {} {} fuer Benutzer '{}' - {}", methode, pfad, fuerLog(auth.getName()), grund);
    }

    private void schreibeProblemDetail(HttpServletResponse response, String meldung, String pfad) throws IOException {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("title", HttpStatus.FORBIDDEN.getReasonPhrase());
        problem.put("status", HttpStatus.FORBIDDEN.value());
        problem.put("detail", meldung);
        problem.put("instance", pfad);
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }

    /** REST-API und die maschinenlesbare API-Beschreibung bekommen JSON statt einer HTML-Seite. */
    static boolean istApi(String pfad) {
        return pfad.equals("/api") || pfad.startsWith("/api/") || pfad.startsWith("/v3/api-docs");
    }

    /**
     * Bereich fuer das Audit-Log, wenn kein einzelner Datensatz betroffen ist:
     * "/maschinen/5/bearbeiten" -> "maschinen", "/api/kunden" -> "api/kunden", Swagger -> "api-dokumentation".
     */
    static String bereich(String pfad) {
        if (pfad.startsWith("/swagger-ui") || pfad.startsWith("/v3/api-docs")) {
            return "api-dokumentation";
        }
        String[] teile = pfad.split("/");
        String erster = teile.length > 1 ? teile[1] : "";
        if (erster.equals("api") && teile.length > 2) {
            return "api/" + teile[2];
        }
        return erster.isEmpty() ? "start" : erster;
    }

    private static String pfad(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String kontext = request.getContextPath();
        return kontext != null && !kontext.isEmpty() && uri.startsWith(kontext) ? uri.substring(kontext.length()) : uri;
    }

    private static String rollen(Authentication auth) {
        String rollen = auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .collect(Collectors.joining(", "));
        return rollen.isEmpty() ? "keine" : rollen;
    }

    /** Benutzernamen fuer das Anwendungs-Log kuerzen und von Zeilenumbruechen befreien (Log-Injection). */
    private static String fuerLog(String text) {
        if (text == null) {
            return "";
        }
        String ohneSteuerzeichen = text.replaceAll("\\p{Cntrl}", " ").strip();
        return ohneSteuerzeichen.length() > 50 ? ohneSteuerzeichen.substring(0, 50) : ohneSteuerzeichen;
    }
}
