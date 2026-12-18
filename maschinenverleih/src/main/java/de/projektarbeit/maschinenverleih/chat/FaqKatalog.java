package de.projektarbeit.maschinenverleih.chat;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.projektarbeit.maschinenverleih.model.ChatFaq;
import de.projektarbeit.maschinenverleih.repository.ChatFaqRepository;

/**
 * Die haeufigen Fragen (FAQ) des Hilfe-Assistenten - aus der Tabelle chat_faq, gepflegt von Administrator und
 * Sachbearbeitung auf der Seite /assistent.
 * <p>
 * Die Reihenfolge (Spalte reihenfolge) zaehlt: Beim Oeffnen des Chats erscheinen die ersten Eintraege mit
 * "auf Start", und bei gleich guten Treffern im Freitext gewinnt der fruehere Eintrag.
 * Nur aktive Eintraege werden verwendet.
 */
@Component
public class FaqKatalog {

    static final Duration GUELTIGKEIT = Duration.ofSeconds(60);

    private final Zwischenspeicher<List<FaqEintrag>> eintraege;

    public FaqKatalog(ChatFaqRepository repository) {
        this.eintraege = new Zwischenspeicher<>(() -> repository.alleSortiert().stream()
                .filter(ChatFaq::isAktiv)
                .map(FaqEintrag::von)
                .toList(), GUELTIGKEIT);
    }

    public List<FaqEintrag> alle() {
        return eintraege.wert();
    }

    public Optional<FaqEintrag> finde(String id) {
        return id == null ? Optional.empty() : alle().stream().filter(eintrag -> eintrag.id().equals(id)).findFirst();
    }

    public List<FaqEintrag> sichtbarFuer(ChatBenutzer benutzer) {
        return alle().stream().filter(eintrag -> eintrag.sichtbarFuer(benutzer)).toList();
    }

    /** Naechster Zugriff laedt neu aus der Datenbank. */
    public void verwerfen() {
        eintraege.verwerfen();
    }

    @TransactionalEventListener(fallbackExecution = true)
    void beiAenderung(AssistentGeaendert ereignis) {
        verwerfen();
    }
}
