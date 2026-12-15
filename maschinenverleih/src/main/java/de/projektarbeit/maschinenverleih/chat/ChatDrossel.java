package de.projektarbeit.maschinenverleih.chat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Schutz vor Missbrauch des Hilfe-Assistenten: begrenzt die Groesse einer Anfrage und die Zahl der Nachrichten
 * je Benutzer (gleitendes Fenster von einer Minute). Laeuft vor dem Controller - also bevor die Anfrage
 * ueberhaupt gelesen wird (registriert in {@link ChatWebKonfiguration}).
 * <p>
 * Gezaehlt werden nur Zeitpunkte, keine Inhalte. Die Zaehler liegen im Arbeitsspeicher und sind nach einem
 * Neustart leer - fuer diesen Zweck genuegt das.
 */
@Component
public class ChatDrossel implements HandlerInterceptor {

    static final long FENSTER_MS = 60_000;

    /** Groesste erlaubte Anfrage in Bytes - eine Nachricht mit 300 Zeichen und Parametern braucht weit weniger. */
    static final long MAX_BYTES = 4_096;

    private final int maxProMinute;
    private final LongSupplier uhr;
    private final ConcurrentHashMap<String, Deque<Long>> zeitpunkte = new ConcurrentHashMap<>();

    @Autowired
    public ChatDrossel(@Value("${app.chat.max-nachrichten-pro-minute:30}") int maxProMinute) {
        this(maxProMinute, System::currentTimeMillis);
    }

    ChatDrossel(int maxProMinute, LongSupplier uhr) {
        this.maxProMinute = maxProMinute;
        this.uhr = uhr;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getContentLengthLong() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Die Nachricht ist zu lang.");
        }
        String benutzer = request.getRemoteUser();
        if (benutzer != null && !erlaubt(benutzer)) {
            throw new ChatGedrosseltException();
        }
        return true;
    }

    /** Zaehlt die Nachricht und sagt, ob sie noch ins Limit passt. */
    boolean erlaubt(String benutzer) {
        long jetzt = uhr.getAsLong();
        boolean[] erlaubt = {false};
        zeitpunkte.compute(benutzer, (name, liste) -> {
            Deque<Long> zeiten = liste == null ? new ArrayDeque<>() : liste;
            while (!zeiten.isEmpty() && zeiten.peekFirst() <= jetzt - FENSTER_MS) {
                zeiten.pollFirst();
            }
            if (zeiten.size() < maxProMinute) {
                zeiten.addLast(jetzt);
                erlaubt[0] = true;
            }
            return zeiten;
        });
        return erlaubt[0];
    }

    /** Zu viele Nachrichten in kurzer Zeit (HTTP 429). */
    static class ChatGedrosseltException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        ChatGedrosseltException() {
            super("Zu viele Chat-Nachrichten");
        }
    }
}
