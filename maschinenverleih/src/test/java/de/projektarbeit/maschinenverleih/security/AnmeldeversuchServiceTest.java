package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureLockedEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/** Unit-Test ohne Datenbank: Zaehlen der Fehlversuche und 15-Minuten-Sperre. */
class AnmeldeversuchServiceTest {

    private BenutzerRepository repository;
    private AuditService auditService;
    private AnmeldeversuchService service;
    private Benutzer benutzer;

    @BeforeEach
    void vorbereiten() {
        repository = mock(BenutzerRepository.class);
        auditService = mock(AuditService.class);
        service = new AnmeldeversuchService(repository, auditService);
        benutzer = new Benutzer("verwaltung", "$2a$04$" + "x".repeat(53), Rolle.ADMINISTRATOR, null);
        when(repository.findByBenutzernameIgnoreCase("verwaltung")).thenReturn(Optional.of(benutzer));
    }

    private static AuthenticationFailureBadCredentialsEvent falschesPasswort(String name) {
        return new AuthenticationFailureBadCredentialsEvent(
                new UsernamePasswordAuthenticationToken(name, "falsch"), new BadCredentialsException("falsch"));
    }

    @Test
    void fuenfFehlversucheSperrenDasKontoFuer15Minuten() {
        for (int i = 0; i < 4; i++) {
            service.fehlversuch(falschesPasswort(" verwaltung "));
        }
        assertThat(benutzer.getFehlversuche()).isEqualTo(4);
        assertThat(benutzer.getGesperrtBis()).isNull();

        service.fehlversuch(falschesPasswort("verwaltung"));

        assertThat(benutzer.getFehlversuche()).isEqualTo(5);
        assertThat(benutzer.istGesperrt(LocalDateTime.now())).isTrue();
        assertThat(benutzer.getGesperrtBis()).isBetween(LocalDateTime.now().plusMinutes(14), LocalDateTime.now().plusMinutes(16));
        verify(auditService, times(5)).protokolliereSicherheitsereignis(eq("verwaltung"),
                eq(AuditAktion.ANMELDUNG_FEHLGESCHLAGEN), eq("benutzer"), any(), anyString());
        verify(auditService).protokolliereSicherheitsereignis(eq("verwaltung"), eq(AuditAktion.KONTO_GESPERRT),
                eq("benutzer"), any(), anyString());
    }

    @Test
    void nachAbgelaufenerSperreBeginntDieZaehlungNeu() {
        benutzer.setFehlversuche(5);
        benutzer.setGesperrtBis(LocalDateTime.now().minusMinutes(1));

        service.fehlversuch(falschesPasswort("verwaltung"));

        assertThat(benutzer.getFehlversuche()).isEqualTo(1);
        assertThat(benutzer.getGesperrtBis()).isNull();
    }

    @Test
    void unbekannterBenutzernameWirdOhneDatensatzProtokolliert() {
        when(repository.findByBenutzernameIgnoreCase("gibt-es-nicht")).thenReturn(Optional.empty());

        service.fehlversuch(falschesPasswort("gibt-es-nicht"));

        verify(auditService).protokolliereSicherheitsereignis(eq("gibt-es-nicht"),
                eq(AuditAktion.ANMELDUNG_FEHLGESCHLAGEN), eq("benutzer"), isNull(), eq("Unbekannter Benutzername"));
        verify(repository, never()).save(any());
    }

    @Test
    void versuchWaehrendDerSperreVerlaengertSieNicht() {
        LocalDateTime sperrende = LocalDateTime.now().plusMinutes(10);
        benutzer.setFehlversuche(5);
        benutzer.setGesperrtBis(sperrende);

        service.gesperrt(new AuthenticationFailureLockedEvent(
                new UsernamePasswordAuthenticationToken("verwaltung", "egal"), new LockedException("gesperrt")));

        assertThat(benutzer.getGesperrtBis()).isEqualTo(sperrende);
        verify(auditService).protokolliereSicherheitsereignis(eq("verwaltung"),
                eq(AuditAktion.ANMELDUNG_FEHLGESCHLAGEN), eq("benutzer"), any(), eq("Anmeldeversuch während aktiver Kontosperre"));
        verify(repository, never()).save(any());
    }

    @Test
    void erfolgreicheAnmeldungSetztZaehlerUndSperreZurueck() {
        benutzer.setFehlversuche(3);
        when(repository.findById(7L)).thenReturn(Optional.of(benutzer));
        var angemeldet = new AngemeldeterBenutzer(7L, "verwaltung", null, Rolle.ADMINISTRATOR, null, true, null);

        service.erfolg(new AuthenticationSuccessEvent(
                UsernamePasswordAuthenticationToken.authenticated(angemeldet, null, angemeldet.getAuthorities())));

        assertThat(benutzer.getFehlversuche()).isZero();
        assertThat(benutzer.getGesperrtBis()).isNull();
        assertThat(benutzer.getLetzteAnmeldung()).isNotNull();
        verify(repository).save(benutzer);
    }
}
