package de.projektarbeit.maschinenverleih.chat;

import java.util.List;
import java.util.function.Predicate;

/**
 * Antwort des Hilfe-Assistenten: Inhalt (Bausteine) und Vorschlaege fuer den naechsten Schritt.
 * Wird als JSON an chat.js geschickt.
 */
public record ChatAntwort(List<Baustein> bausteine, List<Vorschlag> vorschlaege) {

    public ChatAntwort {
        bausteine = List.copyOf(bausteine);
        vorschlaege = List.copyOf(vorschlaege);
    }

    /** Nur die Vorschlaege behalten, die der Benutzer auch ausfuehren darf. */
    public ChatAntwort nurVorschlaege(Predicate<Vorschlag> erlaubt) {
        return new ChatAntwort(bausteine, vorschlaege.stream().filter(erlaubt).toList());
    }
}
