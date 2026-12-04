package de.projektarbeit.maschinenverleih.service;

import java.util.List;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import de.projektarbeit.maschinenverleih.dto.AuditLogResponse;
import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.AuditLog;
import de.projektarbeit.maschinenverleih.repository.AuditLogRepository;

@Service
public class AuditService {

    // Wenn niemand angemeldet ist (z. B. beim Start der Anwendung oder in Service-Tests)
    static final String SYSTEM = "system";

    // Fehlversuch ohne verwertbaren Benutzernamen
    static final String UNBEKANNT = "unbekannt";

    // Spalte audit_log.benutzer ist VARCHAR(100)
    private static final int MAX_BENUTZER_LAENGE = 100;

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Fachliche Aenderung protokollieren - als Benutzer zaehlt der aktuell angemeldete. */
    public void protokolliere(AuditAktion aktion, String tabelle, Long datensatzId, Object alt, Object neu) {
        repository.save(new AuditLog(angemeldeterBenutzer(), aktion, tabelle, datensatzId,
                alt == null ? null : alt.toString(),
                neu == null ? null : neu.toString()));
    }

    /**
     * Sicherheitsereignis protokollieren (Fehlversuch, Kontosperre, Passwortwechsel ...).
     * Der Benutzername kann eine beliebige Eingabe aus dem Anmeldeformular sein - deshalb wird er gekuerzt
     * und von Zeilenumbruechen befreit. Passwoerter oder Hashes gehoeren NIE in {@code details}.
     *
     * @param datensatzId ID des Benutzerkontos; {@code null}, wenn es den Benutzernamen nicht gibt
     */
    public void protokolliereSicherheitsereignis(String benutzername, AuditAktion aktion, String tabelle,
            Long datensatzId, String details) {
        String name = bereinige(benutzername);
        repository.save(new AuditLog(name.isEmpty() ? UNBEKANNT : name, aktion, tabelle, datensatzId, null, details));
    }

    public List<AuditLogResponse> historie(String tabelle, Long datensatzId) {
        return repository.findByTabelleAndDatensatzIdOrderByZeitpunktDesc(tabelle, datensatzId).stream()
                .map(AuditLogResponse::von)
                .toList();
    }

    private static String angemeldeterBenutzer() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return SYSTEM;
        }
        String name = bereinige(auth.getName());
        return name.isEmpty() ? SYSTEM : name;
    }

    /** Steuerzeichen (z. B. Zeilenumbrueche) entfernen und auf die Spaltenlaenge kuerzen. */
    static String bereinige(String text) {
        if (text == null) {
            return "";
        }
        String ohneSteuerzeichen = text.replaceAll("\\p{Cntrl}", " ").strip();
        return ohneSteuerzeichen.length() > MAX_BENUTZER_LAENGE
                ? ohneSteuerzeichen.substring(0, MAX_BENUTZER_LAENGE)
                : ohneSteuerzeichen;
    }
}
