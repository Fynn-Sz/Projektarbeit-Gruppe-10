package de.projektarbeit.maschinenverleih.chat;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import de.projektarbeit.maschinenverleih.model.Berechtigung;

/**
 * Wer mit dem Hilfe-Assistenten spricht und was er darf. Grundlage sind dieselben Berechtigungen wie fuer die
 * Seiten (SecurityConfig) - der Assistent bekommt keine eigenen Rechte und kann nichts, was der Benutzer nicht
 * auch selbst darf.
 */
public record ChatBenutzer(String benutzername, Set<Berechtigung> berechtigungen) {

    public ChatBenutzer {
        berechtigungen = berechtigungen.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(berechtigungen));
    }

    /** Berechtigungen aus der Anmeldung lesen; Rollen ("ROLE_...") und Unbekanntes werden uebersprungen. */
    public static ChatBenutzer von(Authentication anmeldung) {
        var berechtigungen = EnumSet.noneOf(Berechtigung.class);
        for (GrantedAuthority recht : anmeldung.getAuthorities()) {
            for (Berechtigung berechtigung : Berechtigung.values()) {
                if (berechtigung.name().equals(recht.getAuthority())) {
                    berechtigungen.add(berechtigung);
                }
            }
        }
        return new ChatBenutzer(anmeldung.getName(), berechtigungen);
    }

    public boolean darf(Berechtigung berechtigung) {
        return berechtigungen.contains(berechtigung);
    }

    /** Mindestens eine der Berechtigungen; eine leere Menge heisst: jeder Angemeldete. */
    public boolean darfEine(Set<Berechtigung> noetig) {
        return noetig.isEmpty() || noetig.stream().anyMatch(berechtigungen::contains);
    }

    /** Wie die Regel fuer /suche und /reservieren in der SecurityConfig. */
    public boolean darfReservieren() {
        return darf(Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN) || darf(Berechtigung.RESERVIERUNGEN_EIGENE);
    }
}
