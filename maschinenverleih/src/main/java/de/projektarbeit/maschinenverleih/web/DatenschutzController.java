package de.projektarbeit.maschinenverleih.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Datenschutzerklaerung (Art. 13 DSGVO). Wie das Impressum fuer alle erreichbar, auch ohne Anmeldung (permitAll in
 * der SecurityConfig), und von jeder Seite ueber die Fusszeile verlinkt.
 * <p>
 * Die Abschnitte fuer geplante Funktionen (Chatbot, Anmeldung mit Google) sind schon vorbereitet, werden aber erst
 * angezeigt, wenn die Funktion live ist: Eine Datenschutzerklaerung darf nur beschreiben, was wirklich passiert.
 * Einschalten ueber app.datenschutz.chatbot (+ app.datenschutz.chatbot-anbieter) bzw. app.datenschutz.google-anmeldung.
 * Hintergrund, Quellen und Checklisten fuer beide Funktionen: docs/datenschutz.md
 */
@Controller
public class DatenschutzController {

    private final boolean chatbot;
    private final String chatbotAnbieter;
    private final boolean googleAnmeldung;

    public DatenschutzController(@Value("${app.datenschutz.chatbot:false}") boolean chatbot,
            @Value("${app.datenschutz.chatbot-anbieter:}") String chatbotAnbieter,
            @Value("${app.datenschutz.google-anmeldung:false}") boolean googleAnmeldung) {
        // Art. 13 Abs. 1 lit. e DSGVO: Ist der Chatbot live, muss der KI-Anbieter (Empfaenger) genannt werden.
        // Lieber beim Start abbrechen als eine Datenschutzerklaerung mit Luecke ausliefern.
        if (chatbot && (chatbotAnbieter == null || chatbotAnbieter.isBlank())) {
            throw new IllegalStateException("app.datenschutz.chatbot=true, aber app.datenschutz.chatbot-anbieter fehlt "
                    + "(Name und Anschrift des KI-Anbieters fuer die Datenschutzerklaerung)");
        }
        this.chatbot = chatbot;
        this.chatbotAnbieter = chatbotAnbieter;
        this.googleAnmeldung = googleAnmeldung;
    }

    @GetMapping("/datenschutz")
    public String datenschutz(Model model) {
        model.addAttribute("seite", "datenschutz");
        model.addAttribute("chatbot", chatbot);
        model.addAttribute("chatbotAnbieter", chatbotAnbieter);
        model.addAttribute("googleAnmeldung", googleAnmeldung);
        return "datenschutz";
    }
}
