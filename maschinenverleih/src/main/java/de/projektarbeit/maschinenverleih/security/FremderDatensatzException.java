package de.projektarbeit.maschinenverleih.security;

import java.io.Serial;

import org.springframework.security.access.AccessDeniedException;

/**
 * Ein Kunde greift auf einen Datensatz zu, der nicht ihm gehoert (z. B. /reservierungen/42 eines anderen Kunden).
 * Als AccessDeniedException landet sie im zentralen {@link ZugriffVerweigertHandler}: Antwort 403 und
 * Eintrag ZUGRIFF_VERWEIGERT im Audit-Log - mit Tabelle und ID des fremden Datensatzes.
 */
public class FremderDatensatzException extends AccessDeniedException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String tabelle;
    private final Long datensatzId;

    public FremderDatensatzException(String tabelle, Long datensatzId) {
        super("Fremder Datensatz (" + tabelle + " #" + datensatzId + ")");
        this.tabelle = tabelle;
        this.datensatzId = datensatzId;
    }

    public String getTabelle() {
        return tabelle;
    }

    public Long getDatensatzId() {
        return datensatzId;
    }
}
