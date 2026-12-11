package de.projektarbeit.maschinenverleih.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.security.BenutzerKontoService.Fehler;
import de.projektarbeit.maschinenverleih.service.AuditService;

/** Unit-Test ohne Datenbank fuer "Passwort ändern". */
class BenutzerKontoServiceTest {

    private static final String ALT = "altes-Passwort-123";
    private static final String NEU = "neues-Passwort-456";

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private BenutzerRepository repository;
    private AuditService auditService;
    private BenutzerKontoService service;
    private Benutzer benutzer;

    @BeforeEach
    void vorbereiten() {
        repository = mock(BenutzerRepository.class);
        auditService = mock(AuditService.class);
        service = new BenutzerKontoService(repository, encoder, auditService);
        benutzer = new Benutzer("verwaltung", encoder.encode(ALT), Rolle.ADMINISTRATOR, null);
        when(repository.findById(1L)).thenReturn(Optional.of(benutzer));
    }

    @Test
    void aendertDasPasswortUndProtokolliertEs() {
        var fehler = service.aenderePasswort(1L, ALT, NEU, NEU);

        assertThat(fehler).isEmpty();
        assertThat(encoder.matches(NEU, benutzer.getPasswortHash())).isTrue();
        assertThat(benutzer.getPasswortGeaendertAm()).isNotNull();
        verify(repository).save(benutzer);
        verify(auditService).protokolliereSicherheitsereignis(eq("verwaltung"), eq(AuditAktion.PASSWORT_GEAENDERT),
                eq("benutzer"), any(), anyString());
    }

    @Test
    void falschesAltesPasswortWirdAbgelehnt() {
        var fehler = service.aenderePasswort(1L, "falsch-falsch-falsch", NEU, NEU);

        assertThat(fehler).extracting(Fehler::feld).containsExactly("altesPasswort");
        assertThat(encoder.matches(ALT, benutzer.getPasswortHash())).isTrue();
        verify(repository, never()).save(any());
    }

    @Test
    void neuesPasswortMussMindestens12ZeichenHaben() {
        var fehler = service.aenderePasswort(1L, ALT, "kurz-11-Zei", "kurz-11-Zei");

        assertThat(fehler).singleElement().satisfies(f -> {
            assertThat(f.feld()).isEqualTo("neuesPasswort");
            assertThat(f.meldung()).contains("12 Zeichen");
        });
        verify(repository, never()).save(any());
    }

    @Test
    void hoechstens72ByteFuerBcrypt() {
        String zuLang = "x".repeat(73);

        assertThat(service.aenderePasswort(1L, ALT, zuLang, zuLang)).extracting(Fehler::feld)
                .containsExactly("neuesPasswort");
    }

    @Test
    void neuesPasswortMussSichVomAltenUnterscheiden() {
        assertThat(service.aenderePasswort(1L, ALT, ALT, ALT)).singleElement()
                .satisfies(f -> assertThat(f.meldung()).contains("unterscheiden"));
    }

    @Test
    void wiederholungMussUebereinstimmen() {
        assertThat(service.aenderePasswort(1L, ALT, NEU, NEU + "x")).extracting(Fehler::feld)
                .containsExactly("neuesPasswortWiederholung");
    }

    @Test
    void leereEingabenWerdenJeFeldGemeldet() {
        assertThat(service.aenderePasswort(1L, "", "", "")).extracting(Fehler::feld)
                .containsExactly("altesPasswort", "neuesPasswort");
    }
}
