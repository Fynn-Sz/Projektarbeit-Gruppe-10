package de.projektarbeit.maschinenverleih.chat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import de.projektarbeit.maschinenverleih.repository.ChatSynonymRepository;

/**
 * Eigene Begriffe des Hilfe-Assistenten (Tabelle chat_synonym), gepflegt auf der Seite /assistent:
 * "Hebebuehne" meint die Kategorie Arbeitsbuehne, "Kohle" das Wort "Preis" usw.
 */
@Component
public class SynonymKatalog {

    /**
     * Ein Begriff und sein Ziel - genau eines von kategorieId, standortId, ersatz ist gesetzt.
     *
     * @param begriff normalisiert (siehe {@link TextNormalisierer}), ein Wort
     */
    public record Synonym(String begriff, Long kategorieId, Long standortId, String ersatz) {
    }

    private final Zwischenspeicher<List<Synonym>> synonyme;

    public SynonymKatalog(ChatSynonymRepository repository) {
        this.synonyme = new Zwischenspeicher<>(() -> repository.alleSortiert().stream()
                .map(s -> new Synonym(s.getBegriff(),
                        s.getKategorie() == null ? null : s.getKategorie().getId(),
                        s.getStandort() == null ? null : s.getStandort().getId(),
                        s.getErsatz()))
                .toList(), FaqKatalog.GUELTIGKEIT);
    }

    public List<Synonym> alle() {
        return synonyme.wert();
    }

    /** Woerter mit eigenem Ersatzwort austauschen ("kohle" -> "preis"); andere bleiben, wie sie sind. */
    public List<String> ersetzeWoerter(List<String> woerter) {
        List<Synonym> mitErsatz = alle().stream().filter(s -> s.ersatz() != null).toList();
        if (mitErsatz.isEmpty()) {
            return woerter;
        }
        var ergebnis = new ArrayList<String>(woerter.size());
        for (String wort : woerter) {
            ergebnis.add(mitErsatz.stream().filter(s -> s.begriff().equals(wort)).map(Synonym::ersatz)
                    .findFirst().orElse(wort));
        }
        return ergebnis;
    }

    public void verwerfen() {
        synonyme.verwerfen();
    }

    @TransactionalEventListener(fallbackExecution = true)
    void beiAenderung(AssistentGeaendert ereignis) {
        verwerfen();
    }
}
