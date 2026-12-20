package de.projektarbeit.maschinenverleih.chat;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import de.projektarbeit.maschinenverleih.model.Berechtigung;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.security.AngemeldeterBenutzer;

/**
 * Wer mit dem Hilfe-Assistenten spricht und was er darf. Grundlage sind dieselben Berechtigungen wie fuer die
 * Seiten (SecurityConfig) - der Assistent bekommt keine eigenen Rechte und kann nichts, was der Benutzer nicht
 * auch selbst darf.
 *
 * @param rolle   Rolle des Kontos - nur fuer die Auswahl der passenden haeufigen Fragen (Zielgruppe),
 *                nie fuer Rechte. {@code null}, wenn unbekannt.
 * @param kundeId Kunde des Kontos (nur Rolle Kunde), sonst {@code null}. Damit zeigt der Assistent einem Kunden
 *                ausschliesslich dessen eigene Reservierungen.
 */
public record ChatBenutzer(String benutzername, Set<Berechtigung> berechtigungen, Rolle rolle, Long kundeId) {

    public ChatBenutzer {
        berechtigungen = berechtigungen.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(berechtigungen));
    }

    /** Benutzer einer Rolle mit genau deren Berechtigungen (z. B. fuer Tests). */
    public static ChatBenutzer mitRolle(String benutzername, Rolle rolle, Long kundeId) {
        return new ChatBenutzer(benutzername, rolle.getBerechtigungen(), rolle, kundeId);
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
        Rolle rolle = null;
        Long kundeId = null;
        if (anmeldung.getPrincipal() instanceof AngemeldeterBenutzer angemeldet) {
            rolle = angemeldet.getRolle();
            kundeId = angemeldet.getKundeId();
        }
        return new ChatBenutzer(anmeldung.getName(), berechtigungen, rolle, kundeId);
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

    /** Sieht die Reservierungen aller Kunden (Mitarbeiter) - sonst nur die eigenen (Kunde). */
    public boolean siehtAlleReservierungen() {
        return darf(Berechtigung.RESERVIERUNGEN_ALLE_LESEN);
    }

    /** Kundenkonto mit eigenen Reservierungen - wie ZugriffsPruefung#istKunde, zusaetzlich mit Kundenbezug. */
    public boolean istKunde() {
        return darf(Berechtigung.RESERVIERUNGEN_EIGENE) && kundeId != null;
    }

    /** Sieht alle Tickets und internen Vorgaenge (Administrator, Sachbearbeitung - nicht Buchhaltung). */
    public boolean siehtAlleTickets() {
        return darf(Berechtigung.TICKETS_ALLE_LESEN);
    }

    /** Darf Tickets bearbeiten und interne Vorgaenge anlegen (Administrator, Sachbearbeitung). */
    public boolean bearbeitetAlleTickets() {
        return darf(Berechtigung.TICKETS_ALLE_BEARBEITEN);
    }

    /** Kundenkonto mit Recht fuer eigene Anliegen. */
    public boolean hatEigeneTickets() {
        return darf(Berechtigung.TICKETS_EIGENE) && kundeId != null;
    }
}
