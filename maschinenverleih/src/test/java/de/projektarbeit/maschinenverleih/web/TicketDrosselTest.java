package de.projektarbeit.maschinenverleih.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class TicketDrosselTest {

    @Test
    void begrenztNeueAnliegenJeKontoProStundeUndGibtNachAblaufWiederFrei() {
        var zeit = new AtomicLong(1_000_000L);
        var drossel = new TicketDrossel(10, zeit::get);

        for (int i = 0; i < 10; i++) {
            assertThat(drossel.erlaubt("kunde-a")).isTrue();
        }
        assertThat(drossel.erlaubt("kunde-a")).isFalse();
        // Ein anderes Konto ist davon unabhaengig
        assertThat(drossel.erlaubt("kunde-b")).isTrue();

        // Nach einer Stunde wird wieder ein Platz frei
        zeit.addAndGet(TicketDrossel.FENSTER_MS);
        assertThat(drossel.erlaubt("kunde-a")).isTrue();
    }
}
