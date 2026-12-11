package de.projektarbeit.maschinenverleih.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.AuditLog;
import de.projektarbeit.maschinenverleih.repository.AuditLogRepository;

/** Unit-Test ohne Datenbank: Wer steht im Audit-Log? */
class AuditServiceTest {

    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final AuditService service = new AuditService(repository);

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    private AuditLog gespeichert() {
        var captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void ohneAnmeldungStehtSystemImProtokoll() {
        service.protokolliere(AuditAktion.GEAENDERT, "maschine", 1L, "alt", "neu");

        assertThat(gespeichert().getBenutzer()).isEqualTo("system");
    }

    @Test
    void angemeldeterBenutzerStehtImProtokoll() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "verwaltung", null, AuthorityUtils.createAuthorityList("ROLE_ADMINISTRATOR")));

        service.protokolliere(AuditAktion.GEAENDERT, "maschine", 1L, "alt", "neu");

        assertThat(gespeichert().getBenutzer()).isEqualTo("verwaltung");
    }

    @Test
    void benutzereingabenWerdenGekuerztUndVonZeilenumbruechenBefreit() {
        service.protokolliereSicherheitsereignis("boese\r\nadmin" + "x".repeat(200), AuditAktion.ANMELDUNG_FEHLGESCHLAGEN,
                "benutzer", null, "Unbekannter Benutzername");

        var eintrag = gespeichert();
        assertThat(eintrag.getBenutzer()).hasSize(100).doesNotContain("\r").doesNotContain("\n").startsWith("boese");
        assertThat(eintrag.getDatensatzId()).isNull();
        assertThat(eintrag.getAlteWerte()).isNull();
    }

    @Test
    void leererNameWirdAlsUnbekanntProtokolliert() {
        service.protokolliereSicherheitsereignis("   ", AuditAktion.ANMELDUNG_FEHLGESCHLAGEN, "benutzer", null, "x");

        assertThat(gespeichert().getBenutzer()).isEqualTo("unbekannt");
    }
}
