package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Bausteine der Freitext-Erkennung: Normalisieren, Tippfehler-Toleranz und Stichwoerter. */
class TextErkennungTest {

    // ---------- TextNormalisierer ----------

    @Test
    void normalisiertUmlauteGrossschreibungUndSatzzeichen() {
        assertThat(TextNormalisierer.normalisiere("Grüße aus GÜTERSLOH!")).isEqualTo("gruesse aus guetersloh");
        assertThat(TextNormalisierer.normalisiere("Straße – Arbeitsbühne?")).isEqualTo("strasse arbeitsbuehne");
        assertThat(TextNormalisierer.normalisiere("Café  crème")).isEqualTo("cafe creme");
        // macOS schickt Umlaute manchmal zerlegt (u + Trema)
        assertThat(TextNormalisierer.normalisiere("Bühne")).isEqualTo("buehne");
        assertThat(TextNormalisierer.normalisiere(null)).isEmpty();
    }

    @Test
    void zerlegtInWoerter() {
        assertThat(TextNormalisierer.woerter("  Ich suche, einen Bagger!  ")).containsExactly("ich", "suche", "einen",
                "bagger");
        assertThat(TextNormalisierer.woerter("?!")).isEmpty();
        assertThat(TextNormalisierer.woerter("")).isEmpty();
    }

    // ---------- Aehnlichkeit ----------

    @Test
    void zaehltTippfehlerEinschliesslichVertauschterBuchstaben() {
        assertThat(Aehnlichkeit.distanz("bager", "bagger")).isEqualTo(1);
        assertThat(Aehnlichkeit.distanz("stron", "storn")).isEqualTo(1);
        assertThat(Aehnlichkeit.distanz("radlader", "radlader")).isZero();
        assertThat(Aehnlichkeit.distanz("", "abc")).isEqualTo(3);
    }

    @Test
    void erlaubtJeNachWortlaengeKeinenEinenOderZweiFehler() {
        assertThat(Aehnlichkeit.gleich("bager", "bagger")).isTrue();
        assertThat(Aehnlichkeit.gleich("arbitsbuene", "arbeitsbuehne")).isTrue();
        assertThat(Aehnlichkeit.gleich("arbitsbune", "arbeitsbuehne")).isFalse();
        // Kurze Woerter nur exakt: sonst waere "hai" gleich "hi"
        assertThat(Aehnlichkeit.gleich("hai", "hi")).isFalse();
        assertThat(Aehnlichkeit.gleich("pries", "preis")).isTrue();
    }

    @Test
    void ersterBuchstabeMussStimmen() {
        assertThat(Aehnlichkeit.gleich("kreis", "preis")).isFalse();
        assertThat(Aehnlichkeit.beginntMit("kreisel", "preis")).isFalse();
    }

    @Test
    void erkenntWortanfaengeAuchMitTippfehler() {
        assertThat(Aehnlichkeit.beginntMit("stornieren", "storn")).isTrue();
        assertThat(Aehnlichkeit.beginntMit("stronieren", "storn")).isTrue();
        assertThat(Aehnlichkeit.beginntMit("passwrt", "passwort")).isTrue();
        assertThat(Aehnlichkeit.beginntMit("sturm", "storn")).isFalse();
    }

    // ---------- Stichwort ----------

    @Test
    void liestDieKurzschreibweise() {
        List<Stichwort> liste = Stichwort.liste("such*  =frei mietpreis*:3 Grüße");
        assertThat(liste).containsExactly(
                new Stichwort("such", true, false, Stichwort.STANDARD_GEWICHT),
                new Stichwort("frei", false, true, Stichwort.STANDARD_GEWICHT),
                new Stichwort("mietpreis", true, false, 3),
                new Stichwort("gruesse", false, false, Stichwort.STANDARD_GEWICHT));
        assertThatThrownBy(() -> Stichwort.liste("preis:0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Stichwort.liste("preis:x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Stichwort.liste("?!")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void strengeStichwoerterVertragenKeineTippfehler() {
        Stichwort frei = Stichwort.liste("=frei").getFirst();
        assertThat(frei.passt("frei")).isTrue();
        assertThat(frei.passt("drei")).isFalse();
        assertThat(frei.passt("freu")).isFalse();
        assertThat(Stichwort.liste("frei:1").getFirst().passt("frie")).isFalse(); // 4 Buchstaben: exakt
    }

    @Test
    void lange_WortstaemmeFindenAuchZusammengesetzteWoerter() {
        Stichwort mietpreis = Stichwort.liste("mietpreis*").getFirst();
        assertThat(mietpreis.passt("tagesmietpreis")).isTrue();
        assertThat(mietpreis.passt("mietpreise")).isTrue();
        // Kurze Staemme nur am Wortanfang: "such" soll nicht in "besuch" stecken
        assertThat(Stichwort.liste("such*").getFirst().passt("besuch")).isFalse();
    }

    @Test
    void jedesStichwortZaehltNurEinmal() {
        List<Stichwort> liste = Stichwort.liste("storn*:3 reservier*:1");
        assertThat(Stichwort.punkte(liste, List.of("storno", "stornieren"))).isEqualTo(3);
        assertThat(Stichwort.punkte(liste, List.of("reservierung", "stornieren"))).isEqualTo(4);
        assertThat(Stichwort.punkte(liste, List.of("hallo"))).isZero();
    }
}
