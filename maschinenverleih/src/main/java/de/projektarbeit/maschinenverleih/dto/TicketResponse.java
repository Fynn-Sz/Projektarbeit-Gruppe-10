package de.projektarbeit.maschinenverleih.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import de.projektarbeit.maschinenverleih.model.MaschinenStatus;
import de.projektarbeit.maschinenverleih.model.ReservierungsStatus;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.model.Ticket;
import de.projektarbeit.maschinenverleih.model.TicketKanal;
import de.projektarbeit.maschinenverleih.model.TicketPrioritaet;
import de.projektarbeit.maschinenverleih.model.TicketStatus;
import de.projektarbeit.maschinenverleih.model.TicketTyp;

/**
 * Fertig geladene Ansicht eines Tickets fuer Controller und Templates (wegen {@code open-in-view=false} ohne
 * offene Lazy-Beziehungen). Fuer Kunden werden Mitarbeiter-Benutzernamen, Prioritaet und Kanal bereits hier
 * weggelassen (Datenminimierung).
 */
public record TicketResponse(
        Long id,
        TicketTyp typ,
        TicketStatus status,
        TicketPrioritaet prioritaet,
        TicketKanal kanal,
        String betreff,
        String beschreibung,
        String ersterVerfasser,
        Long kundeId,
        String kundeAnzeigename,
        String kundennummer,
        Long reservierungId,
        LocalDate reservierungVon,
        LocalDate reservierungBis,
        ReservierungsStatus reservierungStatus,
        Long maschineId,
        String maschineBezeichnung,
        String maschineInventarnummer,
        MaschinenStatus maschineStatus,
        String erstelltVon,
        Long zustaendigId,
        String zustaendig,
        String loesung,
        LocalDateTime erstelltAm,
        LocalDateTime geaendertAm,
        LocalDateTime geloestAm,
        LocalDateTime geschlossenAm) {

    /** Vollstaendige Mitarbeitersicht. */
    public static TicketResponse von(Ticket t) {
        return von(t, true);
    }

    /**
     * Sicht je Zielgruppe: Bei {@code fuerMitarbeiter = false} bleiben Mitarbeiternamen, Prioritaet, Kanal
     * und interner Maschinenstatus {@code null}.
     */
    public static TicketResponse von(Ticket t, boolean fuerMitarbeiter) {
        var kunde = t.getKunde();
        var reservierung = t.getReservierung();
        var maschine = t.getMaschine();
        var ersteller = t.getErstelltVon();
        var bearbeiter = t.getZustaendig();
        boolean vomKunden = ersteller.getRolle() == Rolle.KUNDE;

        String ersterVerfasser;
        if (fuerMitarbeiter) {
            String kundenName = kunde != null ? kunde.getAnzeigename()
                    : (ersteller.getKunde() != null ? ersteller.getKunde().getAnzeigename() : ersteller.getBenutzername());
            ersterVerfasser = vomKunden ? "Kunde: " + kundenName : ersteller.getBenutzername();
        } else {
            // Der erste Eintrag ist die Meldung selbst - hat sie ein Mitarbeiter erfasst (Telefon, Rueckgabe),
            // ist sie keine "Antwort"
            ersterVerfasser = vomKunden ? "Ihre Nachricht" : "Erfasst von der Sachbearbeitung";
        }

        return new TicketResponse(
                t.getId(),
                t.getTyp(),
                t.getStatus(),
                fuerMitarbeiter ? t.getPrioritaet() : null,
                fuerMitarbeiter ? t.getKanal() : null,
                t.getBetreff(),
                t.getBeschreibung(),
                ersterVerfasser,
                kunde == null ? null : kunde.getId(),
                fuerMitarbeiter && kunde != null ? kunde.getAnzeigename() : null,
                fuerMitarbeiter && kunde != null ? kunde.getKundennummer() : null,
                reservierung == null ? null : reservierung.getId(),
                reservierung == null ? null : reservierung.getVon(),
                reservierung == null ? null : reservierung.getBis(),
                reservierung == null ? null : reservierung.getStatus(),
                maschine == null ? null : maschine.getId(),
                maschine == null ? null : maschine.getBezeichnung(),
                maschine == null ? null : maschine.getInventarnummer(),
                fuerMitarbeiter && maschine != null ? maschine.getStatus() : null,
                fuerMitarbeiter ? (vomKunden && kunde != null
                        ? "Kunde: " + kunde.getAnzeigename()
                        : ersteller.getBenutzername()) : null,
                fuerMitarbeiter && bearbeiter != null ? bearbeiter.getId() : null,
                fuerMitarbeiter && bearbeiter != null ? bearbeiter.getBenutzername() : null,
                t.getLoesung(),
                t.getErstelltAm(),
                t.getGeaendertAm(),
                t.getGeloestAm(),
                t.getGeschlossenAm());
    }

    /** Wartezeit seit Eingang fuer die Anzeige: "heute", "seit gestern", "seit N Tagen". */
    public String wartezeit(LocalDate heute) {
        return wartezeitText(erstelltAm, heute);
    }

    public static String wartezeitText(LocalDateTime erstelltAm, LocalDate heute) {
        if (erstelltAm == null || heute == null) {
            return "";
        }
        long tage = ChronoUnit.DAYS.between(erstelltAm.toLocalDate(), heute);
        if (tage <= 0) {
            return "heute";
        }
        if (tage == 1) {
            return "seit gestern";
        }
        return "seit " + tage + " Tagen";
    }
}
