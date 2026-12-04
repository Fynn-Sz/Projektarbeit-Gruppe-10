package de.projektarbeit.maschinenverleih.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Das Impressum ist ohne Anmeldung erreichbar und von jeder Seite aus der Fusszeile verlinkt. */
@SpringBootTest
@AutoConfigureMockMvc
class ImpressumIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void impressumIstOhneAnmeldungErreichbar() throws Exception {
        mvc.perform(get("/impressum"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fynn Szepat")))
                .andExpect(content().string(containsString("51643 Gummersbach")))
                .andExpect(content().string(containsString("mailto:fynn.coding@gmail.com")))
                .andExpect(content().string(containsString("tel:+491736302799")));
    }

    @Test
    void fusszeileVerlinktDasImpressumAuchAufDerAnmeldeseite() throws Exception {
        mvc.perform(get("/anmelden"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/impressum\"")));
        // Angemeldet: ebenfalls erreichbar, der Link in der Fusszeile ist als aktuelle Seite markiert
        mvc.perform(get("/impressum").with(user("kunde").roles("KUNDE")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/impressum\" aria-current=\"page\"")));
    }
}
