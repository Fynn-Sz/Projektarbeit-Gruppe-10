package de.projektarbeit.maschinenverleih.service;

import java.util.List;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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

    // Spalte audit_log.tabelle ist VARCHAR(50); Details (neue_werte, TEXT) auf eine lesbare Laenge begrenzen
    private static final int MAX_TABELLE_LAENGE = 50;
    private static final int MAX_DETAILS_LAENGE = 500;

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

    /**
     * Verweigerten Zugriff (HTTP 403) protokollieren - in eigener Transaktion (REQUIRES_NEW), damit der Eintrag
     * in jedem Fall bestehen bleibt, auch wenn eine umgebende Transaktion zurueckgerollt wird.
     * Bereich und Details enthalten Teile der aufgerufenen Adresse (Eingabe von aussen): Steuerzeichen werden
     * entfernt und die Laenge begrenzt.
     *
     * @param tabelleOderBereich z. B. "reservierung" (fremder Datensatz) oder "maschinen" (gesperrter Bereich)
     * @param datensatzId        ID des fremden Datensatzes, sonst {@code null}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void protokolliereZugriffVerweigert(String benutzername, String tabelleOderBereich, Long datensatzId,
            String details) {
        String bereich = bereinige(tabelleOderBereich, MAX_TABELLE_LAENGE);
        protokolliereSicherheitsereignis(benutzername, AuditAktion.ZUGRIFF_VERWEIGERT,
                bereich.isEmpty() ? UNBEKANNT : bereich, datensatzId, bereinige(details, MAX_DETAILS_LAENGE));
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
        return bereinige(text, MAX_BENUTZER_LAENGE);
    }

    static String bereinige(String text, int maxLaenge) {
        if (text == null) {
            return "";
        }
        String ohneSteuerzeichen = text.replaceAll("\\p{Cntrl}", " ").strip();
        return ohneSteuerzeichen.length() > maxLaenge
                ? ohneSteuerzeichen.substring(0, maxLaenge)
                : ohneSteuerzeichen;
    }
}
