package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Schutzregeln in den Antwort-Bausteinen und der Anfrage. */
class BausteinTest {

    @Test
    void linksNurInnerhalbDerAnwendung() {
        assertThat(new Baustein.Verweis("Suche", "/suche?von=2026-01-01").url()).isEqualTo("/suche?von=2026-01-01");
        for (String fremd : new String[] {"https://example.com", "//example.com", "/\\example.com", "javascript:alert(1)",
                "suche", "", null}) {
            assertThatThrownBy(() -> new Baustein.Verweis("Link", fremd)).as(fremd)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void anfrageVerwirftLeereParameter() {
        var parameter = new HashMap<String, String>();
        parameter.put("kategorie", "1");
        parameter.put("standort", null);
        parameter.put(null, "x");
        var anfrage = new ChatAnfrage(null, ChatAktion.MASCHINE_SUCHEN, parameter);
        assertThat(anfrage.parameter()).containsExactly(Map.entry("kategorie", "1"));
        assertThat(new ChatAnfrage("Hallo", null, null).parameter()).isEmpty();
    }
}
