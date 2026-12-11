package de.projektarbeit.maschinenverleih.service.mail;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Alle Angaben fuer eine Reservierungs- oder Stornierungsmail als unveraenderliche Kopie.
 *
 * Warum eine Kopie und nicht die Entity? Die Mail wird erst NACH dem Commit in einem anderen Thread
 * verschickt. Dann ist die Datenbanktransaktion schon zu - und wegen spring.jpa.open-in-view=false
 * und FetchType.LAZY koennten Kunde, Maschine und Standort dort nicht mehr nachgeladen werden.
 * Deshalb fuellt der ReservierungService dieses Record, solange die Transaktion noch offen ist.
 *
 * @param empfaengerEmail darf null sein (importierte Altkunden ohne E-Mail) - dann wird nichts versendet
 * @param ablehnungsgrund nur bei Typ ABGELEHNT gesetzt, sonst null
 * @param standortAdresse "Industriestrasse 12, 33602 Bielefeld" oder null, falls keine Adresse hinterlegt ist
 */
public record ReservierungsMailEvent(
        Typ typ,
        Long reservierungId,
        String empfaengerEmail,
        String briefanrede,
        String kundenname,
        String kundennummer,
        String maschinenBezeichnung,
        String inventarnummer,
        String standortName,
        String standortAdresse,
        LocalDate von,
        LocalDate bis,
        long mietTage,
        BigDecimal tagesmietpreis,
        BigDecimal voraussichtlicherPreis,
        LocalDateTime zeitpunkt,
        String ablehnungsgrund) {

    /** Welche Mail: Anfrage eingegangen, Reservierung bestaetigt, Anfrage abgelehnt, Reservierung storniert. */
    public enum Typ {
        ANGEFRAGT,
        BESTAETIGT,
        ABGELEHNT,
        STORNIERT
    }
}
