package de.projektarbeit.maschinenverleih.security;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.BenutzerAendernRequest;
import de.projektarbeit.maschinenverleih.dto.BenutzerAnlegenRequest;
import de.projektarbeit.maschinenverleih.dto.BenutzerResponse;
import de.projektarbeit.maschinenverleih.dto.KundeResponse;
import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Kunde;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;
import de.projektarbeit.maschinenverleih.service.KundeService;

/**
 * Benutzer- und Rollenverwaltung (Ticket 2 zu US 8) - nur mit der Berechtigung BENUTZER_VERWALTEN (Administrator).
 * Zusaetzlich zur URL-Regel /benutzer/** in der SecurityConfig ist der Service selbst geschuetzt (@PreAuthorize).
 * <p>
 * Regeln:
 * <ul>
 *   <li>Benutzername eindeutig (Gross-/Kleinschreibung egal), danach unveraenderlich.</li>
 *   <li>Rolle KUNDE: genau ein Kunde, und jeder Kunde hat hoechstens ein Konto. Mitarbeiterrollen
 *       (Administrator, Sachbearbeitung, Buchhaltung): kein Kunde.</li>
 *   <li>Der letzte aktive Administrator kann weder deaktiviert noch einer anderen Rolle zugeordnet werden -
 *       sonst koennte niemand mehr Benutzer verwalten.</li>
 *   <li>Jede Aenderung steht mit vorher/nachher im Audit-Log; Passwoerter und Hashes nie.</li>
 *   <li>Nach Rollenwechsel, anderem Kunden, neuem Passwort oder Deaktivierung enden alle Sitzungen des Kontos sofort.</li>
 * </ul>
 * Fehler kommen als ResponseStatusException (400/404/409). Die Meldungen beginnen mit dem Feldnamen,
 * damit das Formular sie dem richtigen Feld zuordnen kann.
 */
@Service
@PreAuthorize("hasAuthority('BENUTZER_VERWALTEN')")
public class BenutzerVerwaltungService {

    public static final String LETZTER_ADMIN = "Der letzte aktive Administrator kann weder deaktiviert "
            + "noch einer anderen Rolle zugeordnet werden.";

    private static final String TABELLE = "benutzer";

    private final BenutzerRepository repository;
    private final KundeService kundeService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final SitzungsVerwaltung sitzungen;

    public BenutzerVerwaltungService(BenutzerRepository repository, KundeService kundeService,
            PasswordEncoder passwordEncoder, AuditService auditService, SitzungsVerwaltung sitzungen) {
        this.repository = repository;
        this.kundeService = kundeService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.sitzungen = sitzungen;
    }

    @Transactional(readOnly = true)
    public List<BenutzerResponse> alle() {
        return repository.findAllByOrderByBenutzernameAsc().stream().map(BenutzerResponse::von).toList();
    }

    @Transactional(readOnly = true)
    public BenutzerResponse finde(Long id) {
        return BenutzerResponse.von(lade(id));
    }

    /** Anzahl aktiver Administratorkonten - bei genau einem blendet die Liste dessen "Deaktivieren" aus. */
    @Transactional(readOnly = true)
    public long anzahlAktiveAdministratoren() {
        return repository.countByRolleAndAktivTrue(Rolle.ADMINISTRATOR);
    }

    /**
     * Kunden fuer die Auswahl im Formular: alle ohne Benutzerkonto - plus der Kunde,
     * der dem gerade bearbeiteten Konto schon zugeordnet ist.
     */
    @Transactional(readOnly = true)
    public List<KundeResponse> waehlbareKunden(Long aktuellerKundeId) {
        Set<Long> vergeben = new HashSet<>(repository.vergebeneKundenIds());
        return kundeService.alle().stream()
                .filter(k -> !vergeben.contains(k.id()) || k.id().equals(aktuellerKundeId))
                .toList();
    }

    @Transactional
    public BenutzerResponse anlegen(BenutzerAnlegenRequest request) {
        String name = request.benutzername() == null ? "" : request.benutzername().trim();
        if (name.isEmpty()) {
            throw fehler(HttpStatus.BAD_REQUEST, "Benutzername ist ein Pflichtfeld");
        }
        if (repository.existsByBenutzernameIgnoreCase(name)) {
            throw fehler(HttpStatus.CONFLICT, "Benutzername '" + name + "' ist bereits vergeben");
        }
        if (request.rolle() == null) {
            throw fehler(HttpStatus.BAD_REQUEST, "Rolle ist ein Pflichtfeld");
        }
        Kunde kunde = request.rolle().brauchtKunde() ? pruefeKunde(request.kundeId(), null) : null;
        pruefePasswort(request.passwort(), request.passwortWiederholung());

        var benutzer = new Benutzer(name, passwordEncoder.encode(request.passwort()), request.rolle(), kunde);
        speichere(benutzer);
        var neu = BenutzerResponse.von(benutzer);
        auditService.protokolliere(AuditAktion.ANGELEGT, TABELLE, neu.id(), null, neu);
        return neu;
    }

    @Transactional
    public BenutzerResponse aendern(Long id, BenutzerAendernRequest request) {
        if (request.rolle() == null) {
            throw fehler(HttpStatus.BAD_REQUEST, "Rolle ist ein Pflichtfeld");
        }
        // Erst die aktiven Administratorkonten sperren, dann das Konto laden - siehe pruefeNichtLetzterAdmin
        List<Benutzer> aktiveAdmins = request.rolle() != Rolle.ADMINISTRATOR
                ? repository.findeUndSperreAktiveAdministratoren() : null;
        var benutzer = lade(id);
        if (aktiveAdmins != null) {
            pruefeNichtLetzterAdmin(aktiveAdmins, id);
        }
        Kunde kunde = request.rolle().brauchtKunde() ? pruefeKunde(request.kundeId(), id) : null;
        boolean neuesPasswort = request.neuesPasswort() != null && !request.neuesPasswort().isEmpty();
        if (neuesPasswort) {
            pruefePasswort(request.neuesPasswort(), request.neuesPasswortWiederholung());
        }

        var alt = BenutzerResponse.von(benutzer);
        boolean rechteGeaendert = benutzer.getRolle() != request.rolle()
                || !Objects.equals(benutzer.getKundeId(), kunde == null ? null : kunde.getId());
        benutzer.setRolleUndKunde(request.rolle(), kunde);
        if (neuesPasswort) {
            benutzer.aenderePasswortHash(passwordEncoder.encode(request.neuesPasswort()), LocalDateTime.now());
        }
        if (neuesPasswort || request.sperreAufheben()) {
            // Neues Passwort vom Administrator (z. B. vergessen) hebt eine Sperre gleich mit auf
            benutzer.setFehlversuche(0);
            benutzer.setGesperrtBis(null);
        }
        speichere(benutzer);

        var neu = BenutzerResponse.von(benutzer);
        if (!alt.equals(neu)) {
            auditService.protokolliere(AuditAktion.GEAENDERT, TABELLE, id, alt, neu);
        }
        if (neuesPasswort) {
            // wer (der Administrator), wann, fuer welches Konto - niemals das Passwort selbst
            auditService.protokolliere(AuditAktion.PASSWORT_GEAENDERT, TABELLE, id, null,
                    "Passwort vom Administrator neu gesetzt");
        }
        if (rechteGeaendert || neuesPasswort) {
            sitzungen.beendeAlleSitzungen(id);
        }
        return neu;
    }

    /** Aktivieren oder deaktivieren. Ein deaktiviertes Konto kann sich nicht mehr anmelden. */
    @Transactional
    public BenutzerResponse statusWechseln(Long id, boolean aktiv) {
        List<Benutzer> aktiveAdmins = aktiv ? null : repository.findeUndSperreAktiveAdministratoren();
        var benutzer = lade(id);
        if (benutzer.isAktiv() == aktiv) {
            return BenutzerResponse.von(benutzer);
        }
        if (aktiveAdmins != null) {
            pruefeNichtLetzterAdmin(aktiveAdmins, id);
        }
        var alt = BenutzerResponse.von(benutzer);
        benutzer.setAktiv(aktiv);
        speichere(benutzer);
        var neu = BenutzerResponse.von(benutzer);
        auditService.protokolliere(AuditAktion.GEAENDERT, TABELLE, id, alt, neu);
        if (!aktiv) {
            sitzungen.beendeAlleSitzungen(id);
        }
        return neu;
    }

    /**
     * Schutz des letzten aktiven Administrators (AK 6). {@code aktiveAdmins} kommt aus
     * {@link BenutzerRepository#findeUndSperreAktiveAdministratoren()}: Die Zeilen sind gesperrt, und die Liste zeigt
     * den Stand der Datenbank - auch wenn eine gleichzeitige Anfrage gerade ein anderes Administratorkonto
     * deaktiviert hat (die zweite Anfrage wartet und sieht danach eines weniger).
     * Gesperrt wird VOR dem Laden des Kontos, damit dessen Stand nach der Sperre aktuell ist.
     */
    private static void pruefeNichtLetzterAdmin(List<Benutzer> aktiveAdmins, Long id) {
        boolean istAktiverAdmin = aktiveAdmins.stream().anyMatch(b -> b.getId().equals(id));
        if (istAktiverAdmin && aktiveAdmins.size() <= 1) {
            throw fehler(HttpStatus.CONFLICT, LETZTER_ADMIN);
        }
    }

    private Kunde pruefeKunde(Long kundeId, Long eigeneBenutzerId) {
        if (kundeId == null) {
            throw fehler(HttpStatus.BAD_REQUEST, "Kunde ist bei der Rolle Kunde ein Pflichtfeld");
        }
        Kunde kunde = kundeService.lade(kundeId); // 404 "Kunde mit ID ... nicht gefunden"
        boolean vergeben = eigeneBenutzerId == null
                ? repository.existsByKunde_Id(kundeId)
                : repository.existsByKunde_IdAndIdNot(kundeId, eigeneBenutzerId);
        if (vergeben) {
            throw fehler(HttpStatus.CONFLICT, "Kunde " + kunde.getKundennummer() + " hat bereits ein Benutzerkonto");
        }
        return kunde;
    }

    private static void pruefePasswort(String passwort, String wiederholung) {
        if (passwort == null || passwort.isEmpty()) {
            throw fehler(HttpStatus.BAD_REQUEST, "Passwort ist ein Pflichtfeld");
        }
        if (passwort.length() < AdminStartKonfiguration.MIN_PASSWORT_LAENGE) {
            throw fehler(HttpStatus.BAD_REQUEST,
                    "Passwort muss mindestens " + AdminStartKonfiguration.MIN_PASSWORT_LAENGE + " Zeichen lang sein");
        }
        if (passwort.getBytes(StandardCharsets.UTF_8).length > AdminStartKonfiguration.MAX_PASSWORT_BYTES) {
            throw fehler(HttpStatus.BAD_REQUEST, "Passwort darf höchstens " + AdminStartKonfiguration.MAX_PASSWORT_BYTES
                    + " Zeichen lang sein (Umlaute zählen doppelt)");
        }
        if (!passwort.equals(wiederholung)) {
            throw fehler(HttpStatus.BAD_REQUEST, "Wiederholung stimmt nicht mit dem Passwort überein");
        }
    }

    /** Sofort schreiben: Verletzt eine gleichzeitige Anfrage eine UNIQUE-Regel, gibt es 409 statt Fehler 500. */
    private void speichere(Benutzer benutzer) {
        try {
            repository.saveAndFlush(benutzer);
        } catch (DataIntegrityViolationException e) {
            throw fehler(HttpStatus.CONFLICT,
                    "Benutzername oder Kunde wurde gerade anderweitig vergeben. Bitte prüfen und erneut speichern.");
        }
    }

    private Benutzer lade(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> fehler(HttpStatus.NOT_FOUND, "Benutzerkonto mit ID " + id + " nicht gefunden"));
    }

    private static ResponseStatusException fehler(HttpStatus status, String meldung) {
        return new ResponseStatusException(status, meldung);
    }
}
