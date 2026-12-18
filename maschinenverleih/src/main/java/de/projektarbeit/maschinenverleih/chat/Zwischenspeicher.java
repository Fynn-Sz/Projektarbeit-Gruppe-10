package de.projektarbeit.maschinenverleih.chat;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Haelt einen aus der Datenbank geladenen Stand fuer kurze Zeit im Speicher. So fragt nicht jede Chat-Nachricht
 * alle Fragen und Begriffe neu ab. Nach Aenderungen ueber die Pflegeseite wird der Stand sofort verworfen
 * ({@link #verwerfen()}); Aenderungen direkt in der Datenbank wirken spaetestens nach der {@code gueltigkeit}.
 */
final class Zwischenspeicher<T> {

    private record Stand<T>(T wert, long geladenUm) {
    }

    private final Supplier<T> laden;
    private final long gueltigkeitNanos;
    private volatile Stand<T> stand;

    Zwischenspeicher(Supplier<T> laden, Duration gueltigkeit) {
        this.laden = laden;
        this.gueltigkeitNanos = gueltigkeit.toNanos();
    }

    T wert() {
        Stand<T> aktuell = stand;
        long jetzt = System.nanoTime();
        if (aktuell == null || jetzt - aktuell.geladenUm() > gueltigkeitNanos) {
            aktuell = new Stand<>(laden.get(), jetzt);
            stand = aktuell;
        }
        return aktuell.wert();
    }

    void verwerfen() {
        stand = null;
    }
}
