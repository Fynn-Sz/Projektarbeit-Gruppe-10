package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/** Unit-Test ohne Datenbank: Repository und Audit-Service sind Mockito-Mocks. */
class AdminStartKonfigurationTest {

    private static final String PASSWORT = "ein-langes-Startpasswort";

    private BenutzerRepository repository;
    private AuditService auditService;
    // Kostenfaktor 4 statt 12: gleiche Pruefung, aber schnell genug fuer Tests
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @BeforeEach
    void vorbereiten() {
        repository = mock(BenutzerRepository.class);
        auditService = mock(AuditService.class);
        when(repository.save(any(Benutzer.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
    }

    private AdminStartKonfiguration start(String benutzer, String passwort) {
        return new AdminStartKonfiguration(repository, encoder, auditService, benutzer, passwort);
    }

    @Test
    void ohneAngabenStartetDieAnwendungOhneKonto() {
        start("", "").run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void nurEineAngabeBrichtDenStartAb() {
        assertThatThrownBy(() -> start("admin", "").run(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> start("", PASSWORT).run(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void zuKurzesOderZuLangesPasswortBrichtDenStartAb() {
        assertThatThrownBy(() -> start("admin", "nur11Zeiche").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("12");
        assertThatThrownBy(() -> start("admin", "x".repeat(73)).run(null))
                .isInstanceOf(IllegalStateException.class);
        // 37 Umlaute = 74 Byte: fuer BCrypt zu lang, obwohl nur 37 Zeichen
        assertThatThrownBy(() -> start("admin", "ä".repeat(37)).run(null))
                .isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void legtDasErsteVerwaltungskontoMitBcryptHashAn() {
        start("  admin  ", PASSWORT).run(null);

        var captor = ArgumentCaptor.forClass(Benutzer.class);
        verify(repository).save(captor.capture());
        var benutzer = captor.getValue();
        assertThat(benutzer.getBenutzername()).isEqualTo("admin");
        assertThat(benutzer.getRolle()).isEqualTo(Rolle.ADMINISTRATOR);
        assertThat(benutzer.getKundeId()).isNull();
        assertThat(benutzer.isAktiv()).isTrue();
        assertThat(benutzer.getPasswortHash()).startsWith("$2a$").isNotEqualTo(PASSWORT);
        assertThat(encoder.matches(PASSWORT, benutzer.getPasswortHash())).isTrue();
        // Im Audit-Log steht das Konto, aber weder Passwort noch Hash
        verify(auditService).protokolliere(eq(AuditAktion.ANGELEGT), eq("benutzer"), isNull(), isNull(), eq(benutzer));
        assertThat(benutzer.toString()).doesNotContain(PASSWORT).doesNotContain(benutzer.getPasswortHash());
    }

    @Test
    void vorhandenesVerwaltungskontoWirdNieUeberschrieben() {
        when(repository.existsByRolle(Rolle.ADMINISTRATOR)).thenReturn(true);

        start("admin", PASSWORT).run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void vorhandenerBenutzernameWirdNieUeberschrieben() {
        when(repository.existsByBenutzernameIgnoreCase(anyString())).thenReturn(true);

        start("Admin", PASSWORT).run(null);

        verify(repository, never()).save(any());
    }
}
