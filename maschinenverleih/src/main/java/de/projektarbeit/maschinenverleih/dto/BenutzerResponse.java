package de.projektarbeit.maschinenverleih.dto;

import java.time.LocalDateTime;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Ein Benutzerkonto fuer die Benutzerverwaltung - bewusst OHNE Passwort-Hash.
 * Der Text von {@link #toString()} landet als "vorher/nachher" im Audit-Trail
 * (gleiches Format wie bei Maschinen und Kunden).
 */
public record BenutzerResponse(
        Long id,
        String benutzername,
        Rolle rolle,
        Long kundeId,
        String kundennummer,
        String kundeAnzeigename,
        boolean aktiv,
        boolean gesperrt,
        LocalDateTime letzteAnmeldung,
        LocalDateTime erstelltAm) {

    public static BenutzerResponse von(Benutzer b) {
        var kunde = b.getKunde();
        return new BenutzerResponse(b.getId(), b.getBenutzername(), b.getRolle(),
                kunde == null ? null : kunde.getId(),
                kunde == null ? null : kunde.getKundennummer(),
                kunde == null ? null : kunde.getAnzeigename(),
                b.isAktiv(), b.istGesperrt(LocalDateTime.now()), b.getLetzteAnmeldung(), b.getErstelltAm());
    }
}
