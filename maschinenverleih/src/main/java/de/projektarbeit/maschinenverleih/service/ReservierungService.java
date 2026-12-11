package de.projektarbeit.maschinenverleih.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.ReservierungRequest;
import de.projektarbeit.maschinenverleih.dto.ReservierungResponse;
import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;
import de.projektarbeit.maschinenverleih.service.mail.ReservierungsMailEvent;

@Service
public class ReservierungService {

    private static final String TABELLE = "reservierung";

    private final ReservierungRepository repository;
    private final MaschineRepository maschineRepository;
    private final KundeService kundeService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public ReservierungService(ReservierungRepository repository, MaschineRepository maschineRepository,
            KundeService kundeService, AuditService auditService, ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.maschineRepository = maschineRepository;
        this.kundeService = kundeService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    /** Hoechstlaenge der Begruendung bei einer Ablehnung (Spalte reservierung.ablehnungsgrund). */
    public static final int MAX_GRUND = 500;

    @Transactional(readOnly = true)
    public List<ReservierungResponse> alle(Long kundeId) {
        return alle(kundeId, null);
    }

    /** Wie {@link #alle(Long)}, optional nur ein Status (z. B. die offenen Anfragen fuer die Sachbearbeitung). */
    @Transactional(readOnly = true)
    public List<ReservierungResponse> alle(Long kundeId, ReservierungsStatus status) {
        return repository.suche(kundeId).stream()
                .filter(r -> status == null || r.getStatus() == status)
                .map(ReservierungResponse::von).toList();
    }

    @Transactional(readOnly = true)
    public long anzahlOffeneAnfragen() {
        return repository.countByStatus(ReservierungsStatus.ANGEFRAGT);
    }

    @Transactional(readOnly = true)
    public ReservierungResponse finde(Long id) {
        return ReservierungResponse.von(lade(id));
    }

    /**
     * Mitarbeiter bucht fuer einen Kunden (Telefon, Schalter, REST-API): sofort verbindlich, Status BESTAETIGT.
     * Die Bestaetigungsmail geht erst nach dem Commit raus (ReservierungsMailListener).
     */
    @Transactional
    public ReservierungResponse reservieren(ReservierungRequest request) {
        return speichere(request, ReservierungsStatus.BESTAETIGT, ReservierungsMailEvent.Typ.BESTAETIGT);
    }

    /**
     * Kunde fragt selbst an: Status ANGEFRAGT. Die Maschine ist damit im Zeitraum schon geblockt (kein zweiter
     * Kunde kann denselben Zeitraum anfragen), verbindlich wird es erst mit der Freigabe durch die Sachbearbeitung.
     */
    @Transactional
    public ReservierungResponse anfragen(ReservierungRequest request) {
        return speichere(request, ReservierungsStatus.ANGEFRAGT, ReservierungsMailEvent.Typ.ANGEFRAGT);
    }

    private ReservierungResponse speichere(ReservierungRequest request, ReservierungsStatus status,
            ReservierungsMailEvent.Typ mail) {
        MaschineService.pruefeZeitraum(request.von(), request.bis());
        var kunde = kundeService.lade(request.kundeId());
        var maschine = maschineRepository.findeUndSperre(request.maschineId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Maschine mit ID " + request.maschineId() + " nicht gefunden"));

        if (maschine.getStatus() != MaschinenStatus.VERFUEGBAR) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Maschine kann derzeit nicht reserviert werden (Status " + maschine.getStatus() + ")");
        }
        if (repository.istBelegt(maschine.getId(), request.von(), request.bis())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Maschine ist im gewählten Zeitraum bereits reserviert");
        }

        var reservierung = repository.save(new Reservierung(kunde, maschine, request.von(), request.bis(), status));
        var neu = ReservierungResponse.von(reservierung);
        auditService.protokolliere(AuditAktion.ANGELEGT, TABELLE, neu.id(), null, neu);
        eventPublisher.publishEvent(baueMailEvent(mail, reservierung, neu));
        return neu;
    }

    /**
     * Sachbearbeitung gibt eine Kundenanfrage frei: ANGEFRAGT -> BESTAETIGT, der Kunde bekommt die
     * Reservierungsbestaetigung. Abgesichert auch hier (nicht nur ueber die Adresse), falls der Service
     * spaeter von anderer Stelle aufgerufen wird.
     */
    @Transactional
    @PreAuthorize("hasAuthority('RESERVIERUNGEN_FREIGEBEN')")
    public ReservierungResponse bestaetigen(Long id) {
        var reservierung = ladeOffeneAnfrage(id, "bestätigt");
        if (reservierung.getVon().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Der Mietbeginn liegt bereits in der Vergangenheit – bitte die Anfrage ablehnen.");
        }
        if (reservierung.getMaschine().getStatus() != MaschinenStatus.VERFUEGBAR) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Die Maschine ist derzeit nicht verfügbar (Status "
                            + reservierung.getMaschine().getStatus().getBezeichnung() + ") – bitte die Anfrage ablehnen.");
        }
        var alt = ReservierungResponse.von(reservierung);
        reservierung.setStatus(ReservierungsStatus.BESTAETIGT);
        return aendere(reservierung, alt, ReservierungsMailEvent.Typ.BESTAETIGT);
    }

    /** Sachbearbeitung lehnt eine Kundenanfrage ab - immer mit Begruendung, die der Kunde per Mail und online sieht. */
    @Transactional
    @PreAuthorize("hasAuthority('RESERVIERUNGEN_FREIGEBEN')")
    public ReservierungResponse ablehnen(Long id, String grund) {
        String begruendung = grund == null ? "" : grund.strip();
        if (begruendung.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte eine Begründung für den Kunden angeben.");
        }
        if (begruendung.length() > MAX_GRUND) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Die Begründung darf höchstens " + MAX_GRUND + " Zeichen lang sein.");
        }
        var reservierung = ladeOffeneAnfrage(id, "abgelehnt");
        var alt = ReservierungResponse.von(reservierung);
        reservierung.ablehnen(begruendung);
        return aendere(reservierung, alt, ReservierungsMailEvent.Typ.ABGELEHNT);
    }

    /** Stornieren bzw. - bei einer offenen Anfrage - Zurueckziehen. Abgelehnte und stornierte bleiben, wie sie sind. */
    @Transactional
    public ReservierungResponse stornieren(Long id) {
        var reservierung = repository.findeUndSperre(id).orElseThrow(() -> nichtGefunden(id));
        if (reservierung.getStatus() == ReservierungsStatus.STORNIERT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reservierung ist bereits storniert");
        }
        if (reservierung.getStatus() == ReservierungsStatus.ABGELEHNT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Abgelehnte Anfragen können nicht storniert werden");
        }
        var alt = ReservierungResponse.von(reservierung);
        reservierung.setStatus(ReservierungsStatus.STORNIERT);
        return aendere(reservierung, alt, ReservierungsMailEvent.Typ.STORNIERT);
    }

    private Reservierung ladeOffeneAnfrage(Long id, String vorgang) {
        var reservierung = repository.findeUndSperre(id).orElseThrow(() -> nichtGefunden(id));
        if (reservierung.getStatus() != ReservierungsStatus.ANGEFRAGT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nur offene Anfragen können " + vorgang
                    + " werden – die Reservierung ist " + reservierung.getStatus().getBezeichnung().toLowerCase() + ".");
        }
        return reservierung;
    }

    private ReservierungResponse aendere(Reservierung reservierung, ReservierungResponse alt,
            ReservierungsMailEvent.Typ mail) {
        var neu = ReservierungResponse.von(reservierung);
        auditService.protokolliere(AuditAktion.GEAENDERT, TABELLE, reservierung.getId(), alt, neu);
        eventPublisher.publishEvent(baueMailEvent(mail, reservierung, neu));
        return neu;
    }

    /**
     * Kopiert alles fuer die Mail Noetige in ein Record - hier, solange die Transaktion noch offen ist und
     * Kunde, Maschine und Standort (FetchType.LAZY) noch nachgeladen werden koennen.
     * Veroeffentlicht wird das Event sofort, verschickt aber erst nach dem Commit.
     */
    private static ReservierungsMailEvent baueMailEvent(ReservierungsMailEvent.Typ typ, Reservierung reservierung,
            ReservierungResponse response) {
        var kunde = reservierung.getKunde();
        var maschine = reservierung.getMaschine();
        var standort = maschine.getStandort();
        return new ReservierungsMailEvent(typ, response.id(), kunde.getEmail(), kunde.getBriefanrede(),
                kunde.getAnzeigename(), kunde.getKundennummer(), maschine.getBezeichnung(),
                maschine.getInventarnummer(), standort.getName(),
                adresse(standort.getStrasse(), standort.getPlz(), standort.getOrt()),
                response.von(), response.bis(), response.mietTage(), response.tagesmietpreis(),
                response.voraussichtlicherPreis(), LocalDateTime.now(), response.ablehnungsgrund());
    }

    /** "Industriestrasse 12, 33602 Bielefeld" - fehlende Teile werden weggelassen, ganz ohne Angaben null. */
    static String adresse(String strasse, String plz, String ort) {
        String plzOrt = String.join(" ", Stream.of(plz, ort)
                .filter(t -> t != null && !t.isBlank()).map(String::strip).toList());
        String ergebnis = String.join(", ", Stream.of(strasse, plzOrt)
                .filter(t -> t != null && !t.isBlank()).map(String::strip).toList());
        return ergebnis.isEmpty() ? null : ergebnis;
    }

    private Reservierung lade(Long id) {
        return repository.findById(id).orElseThrow(() -> nichtGefunden(id));
    }

    private static ResponseStatusException nichtGefunden(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservierung mit ID " + id + " nicht gefunden");
    }
}
