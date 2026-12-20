package de.projektarbeit.maschinenverleih.web;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Schutz vor Missbrauch beim Melden neuer Anliegen (US 17, Soll): begrenzt die Anzahl neu angelegter
 * Tickets je Kundenkonto auf ein gleitendes Fenster von einer Stunde (Vorbild {@code ChatDrossel}).
 * <p>
 * Gezaehlt werden nur Zeitpunkte im Arbeitsspeicher, keine Inhalte. Mitarbeiterkonten werden nicht gedrosselt.
 */
@Component
public class TicketDrossel {

    static final long FENSTER_MS = 3_600_000L;

    private final int maxProStunde;
    private final LongSupplier uhr;
    private final ConcurrentHashMap<String, Deque<Long>> zeitpunkte = new ConcurrentHashMap<>();

    @Autowired
    public TicketDrossel(@Value("${app.ticket.max-pro-stunde:10}") int maxProStunde) {
        this(maxProStunde, System::currentTimeMillis);
    }

    TicketDrossel(int maxProStunde, LongSupplier uhr) {
        this.maxProStunde = maxProStunde;
        this.uhr = uhr;
    }

    /** Zaehlt ein neues Anliegen dieses Benutzers und liefert {@code true}, solange das Stundenlimit nicht erreicht ist. */
    public boolean erlaubt(String benutzername) {
        if (benutzername == null || benutzername.isBlank()) {
            return true;
        }
        long jetzt = uhr.getAsLong();
        boolean[] erlaubt = {false};
        zeitpunkte.compute(benutzername, (name, liste) -> {
            Deque<Long> zeiten = liste == null ? new ArrayDeque<>() : liste;
            while (!zeiten.isEmpty() && zeiten.peekFirst() <= jetzt - FENSTER_MS) {
                zeiten.pollFirst();
            }
            if (zeiten.size() < maxProStunde) {
                zeiten.addLast(jetzt);
                erlaubt[0] = true;
            }
            return zeiten;
        });
        return erlaubt[0];
    }
}
