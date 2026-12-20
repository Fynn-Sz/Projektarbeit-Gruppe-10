package de.projektarbeit.maschinenverleih.service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.TicketNachrichtProtokoll;
import de.projektarbeit.maschinenverleih.dto.TicketNachrichtResponse;
import de.projektarbeit.maschinenverleih.dto.TicketProtokoll;
import de.projektarbeit.maschinenverleih.dto.TicketRequest;
import de.projektarbeit.maschinenverleih.dto.TicketResponse;
import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Kunde;
import de.projektarbeit.maschinenverleih.model.Maschine;
import de.projektarbeit.maschinenverleih.model.Reservierung;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketNachricht;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.model.TicketTyp;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.repository.ReservierungRepository;
import de.projektarbeit.maschinenverleih.repository.TicketNachrichtRepository;
import de.projektarbeit.maschinenverleih.repository.TicketRepository;
import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;
import de.projektarbeit.maschinenverleih.security.ZugriffsPruefung;

/**
 * Fachlogik des Ticketsystems (US 17, Stufe 1 / MVP): Anlegen, Zustaendigkeit, Prioritaet, Verlauf mit
 * oeffentlichen Nachrichten und internen Notizen sowie Lebenszyklus mit Zeilensperre und Audit-Protokollierung
 * ohne Freitexte.
 */
@Service
public class TicketService {

    public static final int MAX_BETREFF = 150;
    public static final int MAX_TEXT = 2000;

    private static final String TABELLE_TICKET = "ticket";
    private static final String TABELLE_NACHRICHT = "ticket_nachricht";

    /** Filteransichten der Mitarbeiterliste. */
    public enum TicketAnsicht {
        OFFEN("Offen"),
        NICHT_ZUGEWIESEN("Nicht zugewiesen"),
        MEINE("Meine Tickets"),
        ALLE("Alle");

        private final String bezeichnung;

        TicketAnsicht(String bezeichnung) {
            this.bezeichnung = bezeichnung;
        }

        public String getBezeichnung() {
            return bezeichnung;
        }

        /** Erlaubt Gross- und Kleinschreibung in URL-Parametern (z. B. ?ansicht=OFFEN oder ?ansicht=offen). */
        public static TicketAnsicht ausParameter(String wert) {
            if (wert == null || wert.isBlank()) {
                return OFFEN;
            }
            String normiert = wert.trim().toUpperCase(java.util.Locale.ROOT);
            if ("UNZUGEWIESEN".equals(normiert)) {
                return NICHT_ZUGEWIESEN;
            }
            try {
                return valueOf(normiert);
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unbekannte Ticketansicht");
            }
        }
    }

    /** Aktives Mitarbeiterkonto fuer die Zuweisungsauswahl. */
    public record BearbeiterAuswahl(Long id, String benutzername, String rolle) {
    }

    /** Kennzahlen fuer die Arbeitsliste auf der Startseite der Mitarbeiter. */
    public record TicketKennzahlen(long offen, long nichtZugewiesen, long kritisch) {
    }

    private static final Comparator<Ticket> SORTIERUNG_ARBEITSLISTE = Comparator
            .comparingInt((Ticket t) -> t.getPrioritaet().getRang())
            .thenComparing(Ticket::getErstelltAm)
            .thenComparing(Ticket::getId);

    private static final Comparator<Ticket> SORTIERUNG_NEUESTE_ZUERST = Comparator
            .comparing(Ticket::getErstelltAm, Comparator.reverseOrder())
            .thenComparing(Ticket::getId, Comparator.reverseOrder());

    private final TicketRepository repository;
    private final TicketNachrichtRepository nachrichtRepository;
    private final ReservierungRepository reservierungRepository;
    private final MaschineRepository maschineRepository;
    private final BenutzerRepository benutzerRepository;
    private final KundeService kundeService;
    private final AuditService auditService;
    private final ZugriffsPruefung zugriff;

    public TicketService(TicketRepository repository, TicketNachrichtRepository nachrichtRepository,
            ReservierungRepository reservierungRepository, MaschineRepository maschineRepository,
            BenutzerRepository benutzerRepository, KundeService kundeService, AuditService auditService,
            ZugriffsPruefung zugriff) {
        this.repository = repository;
        this.nachrichtRepository = nachrichtRepository;
        this.reservierungRepository = reservierungRepository;
        this.maschineRepository = maschineRepository;
        this.benutzerRepository = benutzerRepository;
        this.kundeService = kundeService;
        this.auditService = auditService;
        this.zugriff = zugriff;
    }

    // ---------- Lesen ----------

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('TICKETS_ALLE_LESEN')")
    public List<TicketResponse> alle(TicketAnsicht ansicht, TicketTyp typ) {
        TicketAnsicht wirksameAnsicht = ansicht == null ? TicketAnsicht.OFFEN : ansicht;
        Long eigeneBenutzerId = wirksameAnsicht == TicketAnsicht.MEINE ? ladeAktuellenBenutzer().getId() : null;

        return repository.alleMitDetails().stream()
                .filter(t -> passtZuAnsicht(t, wirksameAnsicht, eigeneBenutzerId))
                .filter(t -> typ == null || t.getTyp() == typ)
                .sorted(wirksameAnsicht == TicketAnsicht.ALLE ? SORTIERUNG_NEUESTE_ZUERST : SORTIERUNG_ARBEITSLISTE)
                .map(t -> TicketResponse.von(t, true))
                .toList();
    }

    private static boolean passtZuAnsicht(Ticket t, TicketAnsicht ansicht, Long eigeneBenutzerId) {
        return switch (ansicht) {
            case OFFEN -> t.getStatus().istOffen();
            case NICHT_ZUGEWIESEN -> t.getStatus().istOffen() && t.getZustaendig() == null;
            case MEINE -> t.getStatus() != TicketStatus.GESCHLOSSEN
                    && t.getZustaendig() != null
                    && Objects.equals(t.getZustaendig().getId(), eigeneBenutzerId);
            case ALLE -> true;
        };
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> eigene(Long kundeId) {
        return repository.vonKunde(kundeId).stream()
                .map(t -> TicketResponse.von(t, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> zuReservierung(Long reservierungId, boolean fuerMitarbeiter) {
        return repository.zuReservierung(reservierungId).stream()
                .map(t -> TicketResponse.von(t, fuerMitarbeiter))
                .toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse finde(Long id, boolean fuerMitarbeiter) {
        Ticket ticket = repository.mitDetails(id).orElseThrow(() -> nichtGefunden(id));
        return TicketResponse.von(ticket, fuerMitarbeiter);
    }

    /**
     * Verlauf eines Tickets: Fuer Kunden ({@code mitIntern = false}) laedt das Repository ausschliesslich
     * oeffentliche Nachrichten; interne Notizen verlassen die Datenbank nicht.
     */
    @Transactional(readOnly = true)
    public List<TicketNachrichtResponse> nachrichten(Long ticketId, boolean mitIntern) {
        List<TicketNachricht> eintraege = mitIntern
                ? nachrichtRepository.alleZuTicket(ticketId)
                : nachrichtRepository.oeffentlicheZuTicket(ticketId);
        return eintraege.stream()
                .map(n -> TicketNachrichtResponse.von(n, mitIntern))
                .toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public List<BearbeiterAuswahl> bearbeiter() {
        return benutzerRepository.findAllByOrderByBenutzernameAsc().stream()
                .filter(Benutzer::isAktiv)
                .filter(b -> b.getRolle().hat(Berechtigung.TICKETS_ALLE_BEARBEITEN))
                .map(b -> new BearbeiterAuswahl(b.getId(), b.getBenutzername(), b.getRolle().getBezeichnung()))
                .toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('TICKETS_ALLE_LESEN')")
    public TicketKennzahlen kennzahlenMitarbeiter() {
        return new TicketKennzahlen(
                repository.anzahlOffen(),
                repository.anzahlOffenNichtZugewiesen(),
                repository.anzahlOffenKritisch());
    }

    @Transactional(readOnly = true)
    public long anzahlWartetAufKunde(Long kundeId) {
        return repository.anzahlWartetAufKunde(kundeId);
    }

    // ---------- Anlegen ----------

    @Transactional
    public TicketResponse anlegen(TicketRequest request, String kanalParameter) {
        if (request.typ() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Art ist ein Pflichtfeld");
        }
        TicketTyp typ = request.typ();
        zugriff.pruefeTicketTypErlaubt(typ);

        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        if (!mitarbeiter && !zugriff.hatEigeneTickets()) {
            throw new AccessDeniedException("Keine Berechtigung zum Anlegen von Tickets");
        }

        String betreff = pruefePflichttext(request.betreff(), MAX_BETREFF,
                "Betreff ist ein Pflichtfeld", "Betreff darf höchstens " + MAX_BETREFF + " Zeichen lang sein");
        String beschreibung = pruefePflichttext(request.beschreibung(), MAX_TEXT,
                "Beschreibung ist ein Pflichtfeld", "Beschreibung darf höchstens " + MAX_TEXT + " Zeichen lang sein");

        Benutzer ersteller = ladeAktuellenBenutzer();
        TicketKanal kanal = bestimmeKanal(mitarbeiter, typ, kanalParameter);

        Kunde kunde = null;
        Reservierung reservierung = null;
        Maschine maschine = null;

        if (typ == TicketTyp.WERKSTATT) {
            if (request.maschineId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Maschine ist beim Werkstattauftrag ein Pflichtfeld");
            }
            maschine = maschineRepository.findById(request.maschineId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Maschine mit ID " + request.maschineId() + " nicht gefunden"));
        } else if (typ == TicketTyp.RUECKGABE) {
            if (request.reservierungId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Reservierung ist bei einer Rückgabe-Abweichung ein Pflichtfeld");
            }
            reservierung = reservierungRepository.mitDetails(request.reservierungId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Reservierung mit ID " + request.reservierungId() + " nicht gefunden"));
            if (reservierung.getStatus() != ReservierungsStatus.BESTAETIGT) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Reservierung muss bestätigt sein, um eine Rückgabe-Abweichung zu erfassen");
            }
            kunde = reservierung.getKunde();
            maschine = reservierung.getMaschine();
        } else {
            Long zielKundeId = zugriff.kundeFuerTicket(request.kundeId());
            if (zielKundeId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kunde ist ein Pflichtfeld");
            }
            kunde = kundeService.lade(zielKundeId);

            if (request.reservierungId() != null) {
                reservierung = reservierungRepository.mitDetails(request.reservierungId())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                                "Reservierung mit ID " + request.reservierungId() + " nicht gefunden"));
                if (!mitarbeiter) {
                    zugriff.pruefeTicketReservierung(reservierung.getKunde().getId(), reservierung.getId());
                } else if (!Objects.equals(reservierung.getKunde().getId(), kunde.getId())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Reservierung gehört nicht zum ausgewählten Kunden");
                }
                maschine = reservierung.getMaschine();
            }
        }

        TicketPrioritaet prioritaet = bestimmePrioritaet(mitarbeiter, typ, request);

        Ticket gespeichert = repository.save(
                new Ticket(typ, prioritaet, kanal, betreff, beschreibung, kunde, reservierung, maschine, ersteller));
        auditService.protokolliere(AuditAktion.ANGELEGT, TABELLE_TICKET, gespeichert.getId(),
                null, TicketProtokoll.von(gespeichert));
        return TicketResponse.von(gespeichert, mitarbeiter);
    }

    private static TicketKanal bestimmeKanal(boolean mitarbeiter, TicketTyp typ, String kanalParameter) {
        if (mitarbeiter) {
            return typ.nurIntern() ? TicketKanal.INTERN : TicketKanal.TELEFON;
        }
        return "ASSISTENT".equalsIgnoreCase(kanalParameter) ? TicketKanal.ASSISTENT : TicketKanal.PORTAL;
    }

    private static TicketPrioritaet bestimmePrioritaet(boolean mitarbeiter, TicketTyp typ, TicketRequest request) {
        if (mitarbeiter && request.prioritaet() != null) {
            return request.prioritaet();
        }
        boolean maschineSteht = typ.mitPrioritaetsfragen() && Boolean.TRUE.equals(request.maschineSteht());
        boolean gefahr = typ.mitPrioritaetsfragen() && Boolean.TRUE.equals(request.gefahr());
        return TicketPrioritaet.berechne(typ, maschineSteht, gefahr);
    }

    // ---------- Zustandsuebergaenge und Nachrichten ----------

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse uebernehmen(Long id) {
        Ticket ticket = ladeUndSperre(id);
        pruefeOffen(ticket, "übernommen werden");
        if (ticket.getZustaendig() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Das Ticket wurde inzwischen von " + ticket.getZustaendig().getBenutzername() + " übernommen.");
        }
        var alt = TicketProtokoll.von(ticket);
        ticket.uebernehmen(ladeAktuellenBenutzer(), LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse zuweisen(Long id, Long bearbeiterId) {
        Ticket ticket = ladeUndSperre(id);
        pruefeOffen(ticket, "zugewiesen werden");
        if (bearbeiterId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte einen Bearbeiter auswählen.");
        }
        Benutzer ziel = benutzerRepository.findById(bearbeiterId)
                .filter(Benutzer::isAktiv)
                .filter(b -> b.getRolle().hat(Berechtigung.TICKETS_ALLE_BEARBEITEN))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Das ausgewählte Konto ist kein aktiver Bearbeiter für Tickets."));
        var alt = TicketProtokoll.von(ticket);
        ticket.zuweisen(ziel, LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse prioritaetAendern(Long id, TicketPrioritaet prioritaet) {
        Ticket ticket = ladeUndSperre(id);
        pruefeOffen(ticket, "geändert werden");
        if (prioritaet == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte eine Priorität auswählen.");
        }
        var alt = TicketProtokoll.von(ticket);
        ticket.prioritaetAendern(prioritaet, LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse antwortVonMitarbeiter(Long id, String text, boolean aufKundeWarten) {
        Ticket ticket = ladeUndSperre(id);
        pruefeOffen(ticket, "beantwortet werden");
        if (ticket.getTyp() == TicketTyp.WERKSTATT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Werkstattaufträge haben keinen Kunden – bitte eine interne Notiz schreiben.");
        }
        String nachrichtText = pruefePflichttext(text, MAX_TEXT,
                "Bitte eine Antwort für den Kunden eingeben.",
                "Die Antwort darf höchstens " + MAX_TEXT + " Zeichen lang sein.");

        Benutzer verfasser = ladeAktuellenBenutzer();
        var alt = TicketProtokoll.von(ticket);
        speichereNachricht(ticket, verfasser, nachrichtText, false);
        ticket.antwortVonMitarbeiter(verfasser, aufKundeWarten, LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    public TicketResponse antwortVonKunde(Long id, String text) {
        Ticket ticket = ladeUndSperre(id);
        zugriff.pruefeTicketSchreibzugriff(ticket.getKundeId(), id);
        pruefeOffen(ticket, "beantwortet werden");
        String nachrichtText = pruefePflichttext(text, MAX_TEXT,
                "Bitte eine Nachricht eingeben.",
                "Die Nachricht darf höchstens " + MAX_TEXT + " Zeichen lang sein.");

        Benutzer verfasser = ladeAktuellenBenutzer();
        var alt = TicketProtokoll.von(ticket);
        speichereNachricht(ticket, verfasser, nachrichtText, false);
        ticket.nachrichtVonKunde(LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, false);
    }

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse notiz(Long id, String text) {
        Ticket ticket = ladeUndSperre(id);
        pruefeNichtGeschlossen(ticket);
        String notizText = pruefePflichttext(text, MAX_TEXT,
                "Bitte einen Text für die interne Notiz eingeben.",
                "Die interne Notiz darf höchstens " + MAX_TEXT + " Zeichen lang sein.");

        Benutzer verfasser = ladeAktuellenBenutzer();
        speichereNachricht(ticket, verfasser, notizText, true);
        ticket.notizVermerken(LocalDateTime.now());
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse loesen(Long id, String loesung) {
        Ticket ticket = ladeUndSperre(id);
        pruefeOffen(ticket, "als gelöst markiert werden");
        String loesungsText = pruefePflichttext(loesung, MAX_TEXT,
                ticket.getTyp() == TicketTyp.WERKSTATT
                        ? "Bitte das Ergebnis des Werkstattauftrags angeben."
                        : "Bitte eine Lösung für den Kunden angeben.",
                "Der Lösungstext darf höchstens " + MAX_TEXT + " Zeichen lang sein.");

        var alt = TicketProtokoll.von(ticket);
        ticket.loesen(ladeAktuellenBenutzer(), loesungsText, LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    @Transactional
    public TicketResponse wiederOeffnen(Long id, String grund) {
        Ticket ticket = ladeUndSperre(id);
        zugriff.pruefeTicketSchreibzugriff(ticket.getKundeId(), id);
        pruefeGeloest(ticket, "wieder geöffnet werden");

        boolean mitarbeiter = zugriff.bearbeitetAlleTickets();
        String grundText = pruefePflichttext(grund, MAX_TEXT,
                mitarbeiter
                        ? "Bitte einen Grund für das Wiederöffnen angeben."
                        : "Bitte beschreiben Sie kurz, warum das Problem weiterhin besteht.",
                "Die Beschreibung darf höchstens " + MAX_TEXT + " Zeichen lang sein.");

        Benutzer verfasser = ladeAktuellenBenutzer();
        var alt = TicketProtokoll.von(ticket);
        // Beim Kunden oeffentliche Nachricht, beim Mitarbeiter interne Notiz
        speichereNachricht(ticket, verfasser, grundText, mitarbeiter);
        ticket.wiederOeffnen(LocalDateTime.now());
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, mitarbeiter);
    }

    /**
     * Schliesst ein geloestes Ticket endgueltig - oder schliesst ein offenes Ticket direkt mit einem
     * Pflicht-Abschlussgrund (z. B. Duplikat).
     */
    @Transactional
    @PreAuthorize("hasAuthority('TICKETS_ALLE_BEARBEITEN')")
    public TicketResponse schliessen(Long id, String abschlussgrund) {
        Ticket ticket = ladeUndSperre(id);
        pruefeNichtGeschlossen(ticket);

        var alt = TicketProtokoll.von(ticket);
        if (ticket.getStatus() == TicketStatus.GELOEST) {
            ticket.schliessenAusGeloest(LocalDateTime.now());
        } else {
            String grundText = pruefePflichttext(abschlussgrund, MAX_TEXT,
                    "Bitte einen Abschlussgrund angeben.",
                    "Der Abschlussgrund darf höchstens " + MAX_TEXT + " Zeichen lang sein.");
            ticket.direktSchliessen(grundText, LocalDateTime.now());
        }
        protokolliereTicketAenderung(ticket, alt);
        return TicketResponse.von(ticket, true);
    }

    // ---------- Zentrale Zustands- und Eingabepruefung ----------

    private static void pruefeNichtGeschlossen(Ticket ticket) {
        if (ticket.getStatus() == TicketStatus.GESCHLOSSEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Das Ticket ist geschlossen – bitte melden Sie ein neues Anliegen.");
        }
    }

    private static void pruefeOffen(Ticket ticket, String vorgang) {
        pruefeNichtGeschlossen(ticket);
        if (!ticket.getStatus().istOffen()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nur offene Tickets können " + vorgang + " – das Ticket ist "
                            + ticket.getStatus().getBezeichnung().toLowerCase() + ".");
        }
    }

    private static void pruefeGeloest(Ticket ticket, String vorgang) {
        pruefeNichtGeschlossen(ticket);
        if (ticket.getStatus() != TicketStatus.GELOEST) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nur gelöste Tickets können " + vorgang + " – das Ticket ist "
                            + ticket.getStatus().getBezeichnung().toLowerCase() + ".");
        }
    }

    private static String pruefePflichttext(String eingabe, int maxLaenge, String leerMeldung, String zuLangMeldung) {
        String bereinigt = eingabe == null ? "" : eingabe.strip();
        if (bereinigt.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, leerMeldung);
        }
        if (bereinigt.length() > maxLaenge) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, zuLangMeldung);
        }
        return bereinigt;
    }

    private void speichereNachricht(Ticket ticket, Benutzer verfasser, String text, boolean intern) {
        TicketNachricht nachricht = nachrichtRepository.save(new TicketNachricht(ticket, verfasser, text, intern));
        auditService.protokolliere(AuditAktion.ANGELEGT, TABELLE_NACHRICHT, nachricht.getId(),
                null, TicketNachrichtProtokoll.von(nachricht));
    }

    private void protokolliereTicketAenderung(Ticket ticket, TicketProtokoll alt) {
        var neu = TicketProtokoll.von(ticket);
        if (!Objects.equals(alt, neu)) {
            auditService.protokolliere(AuditAktion.GEAENDERT, TABELLE_TICKET, ticket.getId(), alt, neu);
        }
    }

    private Ticket ladeUndSperre(Long id) {
        return repository.findeUndSperre(id).orElseThrow(() -> nichtGefunden(id));
    }

    private Benutzer ladeAktuellenBenutzer() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Nicht angemeldet");
        }
        if (auth.getPrincipal() instanceof AngemeldeterBenutzer angemeldet && angemeldet.getId() != null) {
            return benutzerRepository.findById(angemeldet.getId())
                    .orElseThrow(() -> new AccessDeniedException("Benutzerkonto nicht gefunden"));
        }
        return benutzerRepository.findByBenutzernameIgnoreCase(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("Benutzerkonto nicht gefunden"));
    }

    private static ResponseStatusException nichtGefunden(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket Nr. " + id + " nicht gefunden");
    }
}
