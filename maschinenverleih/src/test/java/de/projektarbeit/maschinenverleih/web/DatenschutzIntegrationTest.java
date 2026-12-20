package de.projektarbeit.maschinenverleih.web;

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
 * Der Abschnitt fuer die geplante Google-Anmeldung erscheint nur, wenn sie eingeschaltet ist.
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

    /** Der Hilfe-Assistent ist live: regelbasiert, ohne KI und Drittanbieter, ohne Speicherung. */
    @Test
    void beschreibtDenHilfeAssistenten() throws Exception {
        mvc.perform(get("/datenschutz"))
                .andExpect(content().string(containsString("href=\"#hilfe-assistent\"")))
                .andExpect(content().string(containsString("Hilfe-Assistent (Chat)")))
                .andExpect(content().string(containsString("ohne künstliche")))
                .andExpect(content().string(containsString("Wir speichern weder")))
                .andExpect(content().string(containsString("Kontakt per E-Mail, Hilfe-Assistent)")))
                .andExpect(content().string(not(containsString("KI-Anbieter"))));
    }

    @Test
    void geplanteGoogleAnmeldungUndTicketsystemStehenErstDrinWennEingeschaltet() throws Exception {
        mvc.perform(get("/datenschutz"))
                .andExpect(content().string(not(containsString("Anmeldung mit Google"))))
                .andExpect(content().string(not(containsString("Anliegen an den Kundenservice (Ticketsystem)"))));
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

    /** Eigener Anwendungskontext mit eingeschalteter Google-Anmeldung. */
    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = "app.datenschutz.google-anmeldung=true")
    class MitGoogleAnmeldung {

        @Autowired
        private MockMvc mvc;

        @Test
        void zeigtDenZusaetzlichenAbschnittMitDrittland() throws Exception {
            mvc.perform(get("/datenschutz"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Anmeldung mit Google")))
                    .andExpect(content().string(containsString("Google Ireland Limited")))
                    .andExpect(content().string(containsString("(Kontakt per E-Mail, Anmeldung mit Google)")));
        }
    }

    /** Eigener Anwendungskontext mit eingeschaltetem Abschnitt fuer das Ticketsystem (US 17). */
    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = "app.datenschutz.tickets=true")
    class MitTicketsystem {

        @Autowired
        private MockMvc mvc;

        @Test
        void zeigtDenAbschnittZumTicketsystemMitLoeschfristen() throws Exception {
            mvc.perform(get("/datenschutz"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"#tickets\"")))
                    .andExpect(content().string(containsString("Anliegen an den Kundenservice (Ticketsystem)")))
                    .andExpect(content().string(containsString("§ 536c BGB")))
                    .andExpect(content().string(containsString("6 Monate nach dem Schließen")))
                    .andExpect(content().string(containsString("§ 257 HGB")))
                    .andExpect(content().string(containsString("Kontakt per E-Mail, Hilfe-Assistent, Ticketsystem)")));
        }
    }
}
