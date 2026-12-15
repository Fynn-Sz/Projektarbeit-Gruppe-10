package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

/** Begrenzung je Benutzer im gleitenden Minutenfenster - mit einer Uhr, die der Test vorstellt. */
class ChatDrosselTest {

    private final AtomicLong uhr = new AtomicLong(1_000_000);
    private final ChatDrossel drossel = new ChatDrossel(3, uhr::get);

    @Test
    void begrenztJeBenutzerUndGibtNachEinerMinuteFrei() {
        assertThat(drossel.erlaubt("anna")).isTrue();
        uhr.addAndGet(10_000);
        assertThat(drossel.erlaubt("anna")).isTrue();
        assertThat(drossel.erlaubt("anna")).isTrue();
        assertThat(drossel.erlaubt("anna")).isFalse();
        assertThat(drossel.erlaubt("ben")).as("andere Benutzer sind nicht betroffen").isTrue();

        // Die erste Nachricht faellt nach genau einer Minute aus dem Fenster - dann ist wieder eine frei
        uhr.addAndGet(ChatDrossel.FENSTER_MS - 10_000);
        assertThat(drossel.erlaubt("anna")).isTrue();
        assertThat(drossel.erlaubt("anna")).isFalse();
    }

    @Test
    void abgelehnteVersucheVerlaengernDieSperreNicht() {
        for (int i = 0; i < 3; i++) {
            drossel.erlaubt("carla");
        }
        for (int i = 0; i < 50; i++) {
            assertThat(drossel.erlaubt("carla")).isFalse();
        }
        uhr.addAndGet(ChatDrossel.FENSTER_MS);
        assertThat(drossel.erlaubt("carla")).isTrue();
    }

    @Test
    void wirftBeiZuVielenNachrichtenUndZuGrossenAnfragen() {
        var anfrage = new MockHttpServletRequest("POST", "/chat/nachricht");
        anfrage.setRemoteUser("dora");
        anfrage.setContent("{\"aktion\":\"START\"}".getBytes());
        for (int i = 0; i < 3; i++) {
            assertThat(drossel.preHandle(anfrage, new MockHttpServletResponse(), new Object())).isTrue();
        }
        assertThatThrownBy(() -> drossel.preHandle(anfrage, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(ChatDrossel.ChatGedrosseltException.class);

        var gross = new MockHttpServletRequest("POST", "/chat/nachricht");
        gross.setRemoteUser("emil");
        gross.setContent(new byte[(int) ChatDrossel.MAX_BYTES + 1]);
        assertThatThrownBy(() -> drossel.preHandle(gross, new MockHttpServletResponse(), new Object()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        fehler -> assertThat(fehler.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));
    }
}
