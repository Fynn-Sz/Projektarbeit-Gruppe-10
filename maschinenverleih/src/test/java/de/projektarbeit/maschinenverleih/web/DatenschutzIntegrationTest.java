package de.projektarbeit.maschinenverleih.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Datenschutzerklaerung (Art. 13 DSGVO): ohne Anmeldung erreichbar, von jeder Seite verlinkt, mit allen Pflichtangaben.
 * Die Abschnitte fuer geplante Funktionen (Chatbot, Google-Anmeldung) erscheinen nur, wenn sie eingeschaltet sind.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DatenschutzIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void istOhneAnmeldungErreichbarUndEnthaeltDiePflichtangaben() throws Exception {
        mvc.perform(get("/datenschutz"))
                .andExpect(status().isOk())
                // Verantwortlicher (Kontaktdaten wie im Impressum)
                .andExpect(content().string(containsString("Fynn Szepat")))
                .andExpect(content().string(containsString("href=\"/impressum\"")))
                // Hoster, Cookies, Rechte, Widerspruch, Aufsichtsbehoerde
                .andExpect(content().string(containsString("STRATO GmbH")))
                .andExpect(content().string(containsString("JSESSIONID")))
                .andExpect(content().string(containsString("XSRF-TOKEN")))
                .andExpect(content().string(containsString("§ 25 Abs. 2 Nr. 2 TDDDG")))
                .andExpect(content().string(containsString("Art. 15 DSGVO")))
                .andExpect(content().string(containsString("Widerspruchsrecht (Art. 21 DSGVO)")))
                .andExpect(content().string(containsString("Informationsfreiheit Nordrhein-Westfalen")))
                .andExpect(content().string(containsString("Stand:")));
    }

    @Test
    void geplanteFunktionenStehenErstDrinWennSieLiveSind() throws Exception {
        mvc.perform(get("/datenschutz"))
                .andExpect(content().string(not(containsString("Chat-Assistent"))))
                .andExpect(content().string(not(containsString("Anmeldung mit Google"))));
    }

    @Test
    void fusszeileVerlinktDieDatenschutzerklaerungAuchAufDerAnmeldeseite() throws Exception {
        mvc.perform(get("/anmelden"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/datenschutz\"")));
        mvc.perform(get("/datenschutz").with(user("kunde").roles("KUNDE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/datenschutz\" aria-current=\"page\"")));
    }

    @Test
    void chatbotOhneEingetragenenAnbieterVerhindertDenStart() {
        assertThatThrownBy(() -> new DatenschutzController(true, " ", false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.datenschutz.chatbot-anbieter");
    }

    /** Eigener Anwendungskontext mit eingeschalteten Funktionen. */
    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = {
            "app.datenschutz.chatbot=true",
            "app.datenschutz.chatbot-anbieter=Beispiel-KI Ireland Ltd., Musterstraße 1, Dublin, Irland",
            "app.datenschutz.google-anmeldung=true" })
    class MitChatbotUndGoogleAnmeldung {

        @Autowired
        private MockMvc mvc;

        @Test
        void zeigtDieZusaetzlichenAbschnitteMitAnbieterUndDrittland() throws Exception {
            mvc.perform(get("/datenschutz"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Chat-Assistent (KI)")))
                    .andExpect(content().string(containsString("Beispiel-KI Ireland Ltd., Musterstraße 1, Dublin, Irland")))
                    .andExpect(content().string(containsString("keine sensiblen Daten")))
                    .andExpect(content().string(containsString("Anmeldung mit Google")))
                    .andExpect(content().string(containsString("Google Ireland Limited")))
                    .andExpect(content().string(containsString("(Kontakt per E-Mail, Chat-Assistent)")));
        }
    }
}
