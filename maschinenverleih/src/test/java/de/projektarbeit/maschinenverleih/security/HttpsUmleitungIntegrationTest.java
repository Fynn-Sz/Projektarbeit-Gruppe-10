package de.projektarbeit.maschinenverleih.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * HTTPS hinter nginx, wie auf dem Server (Profil prod): Aufrufe von aussen ueber http werden auf https
 * umgeleitet, der Gesundheitscheck des Deploys (http://127.0.0.1:8080/) aber nicht.
 */
@SpringBootTest(properties = {
        "app.security.https-erzwingen=true",
        "server.forward-headers-strategy=framework"
})
@AutoConfigureMockMvc
class HttpsUmleitungIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void httpVonAussenWirdAufHttpsUmgeleitet() throws Exception {
        mvc.perform(get("http://bbk-it-10.de/anmelden").header("X-Forwarded-Proto", "http"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("https://bbk-it-10.de/anmelden"));
    }

    @Test
    void httpsVonAussenSendetHsts() throws Exception {
        mvc.perform(get("http://bbk-it-10.de/anmelden").header("X-Forwarded-Proto", "https"))
                .andExpect(status().isOk())
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000"));
    }

    @Test
    void gesundheitscheckAufDemServerWirdNichtUmgeleitet() throws Exception {
        // wie "curl -sf http://127.0.0.1:8080/" in deploy.yml: Weiterleitung zur Anmeldung (302), nicht auf https
        mvc.perform(get("http://127.0.0.1:8080/"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/anmelden"));
    }
}
