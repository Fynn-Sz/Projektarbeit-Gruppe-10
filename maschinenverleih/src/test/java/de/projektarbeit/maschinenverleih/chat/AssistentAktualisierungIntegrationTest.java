package de.projektarbeit.maschinenverleih.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.ChatFaqRequest;
import de.projektarbeit.maschinenverleih.dto.ChatSynonymRequest;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Ohne Test-Transaktion: Aenderungen werden wirklich gespeichert, damit das Ereignis nach dem Commit die
 * Zwischenspeicher leert - der Assistent kennt eine neue Frage sofort und nicht erst nach 60 Sekunden.
 * {@link #aufraeumen()} entfernt alles wieder.
 */
@SpringBootTest
@WithMockUser(username = AssistentAktualisierungIntegrationTest.BENUTZER, authorities = "CHAT_PFLEGEN")
class AssistentAktualisierungIntegrationTest {

    static final String BENUTZER = "test-pflege-aktualisierung";
    private static final String FRAGE = "Aktualisierungstest: Gibt es den Sofortdienst?";
    private static final String BEGRIFF = "sofortwortaktualisierung";

    @Autowired
    private AssistentPflegeService pflege;

    @Autowired
    private FaqKatalog faqKatalog;

    @Autowired
    private SynonymKatalog synonymKatalog;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM chat_faq WHERE frage = ?", FRAGE);
        jdbc.update("DELETE FROM chat_synonym WHERE begriff = ?", BEGRIFF);
        jdbc.update("DELETE FROM audit_log WHERE benutzer = ?", BENUTZER);
        faqKatalog.verwerfen();
        synonymKatalog.verwerfen();
    }

    @Test
    void neueUndGeloeschteFragenWirkenSofort() {
        assertThat(faqKatalog.alle()).extracting(FaqEintrag::frage).doesNotContain(FRAGE); // Zwischenspeicher gefuellt

        var faq = pflege.frageAnlegen(new ChatFaqRequest(FRAGE, "Ja.", null, null, "sofortdienst:3", Set.of(Rolle.KUNDE),
                900, false, false, true));
        assertThat(faqKatalog.alle()).extracting(FaqEintrag::frage).contains(FRAGE);

        pflege.frageLoeschen(faq.getId());
        assertThat(faqKatalog.alle()).extracting(FaqEintrag::frage).doesNotContain(FRAGE);
        assertThat(jdbc.queryForList("SELECT aktion FROM audit_log WHERE benutzer = ? AND tabelle = 'chat_faq' ORDER BY id",
                String.class, BENUTZER)).containsExactly("ANGELEGT", "GELOESCHT");
    }

    @Test
    void neueBegriffeWirkenSofortUndFehlerAendernNichts() {
        assertThat(synonymKatalog.alle()).extracting(SynonymKatalog.Synonym::begriff).doesNotContain(BEGRIFF);

        var begriff = pflege.begriffAnlegen(new ChatSynonymRequest(BEGRIFF, "wort", "preis"));
        assertThat(synonymKatalog.alle()).extracting(SynonymKatalog.Synonym::begriff).contains(BEGRIFF);

        // Doppelt: Fehler, keine zweite Zeile, kein weiterer Audit-Eintrag
        assertThatThrownBy(() -> pflege.begriffAnlegen(new ChatSynonymRequest(BEGRIFF, "wort", "kosten")))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chat_synonym WHERE begriff = ?", Integer.class, BEGRIFF))
                .isEqualTo(1);

        pflege.begriffLoeschen(begriff.getId());
        assertThat(synonymKatalog.alle()).extracting(SynonymKatalog.Synonym::begriff).doesNotContain(BEGRIFF);
        assertThat(jdbc.queryForList("SELECT aktion FROM audit_log WHERE benutzer = ? AND tabelle = 'chat_synonym' "
                + "ORDER BY id", String.class, BENUTZER)).containsExactly("ANGELEGT", "GELOESCHT");
    }
}
