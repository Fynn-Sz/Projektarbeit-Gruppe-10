package de.projektarbeit.maschinenverleih.security;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;

/**
 * Der angemeldete Benutzer, wie Spring Security ihn in der Sitzung haelt.
 * Nach erfolgreicher Anmeldung loescht Spring den Passwort-Hash ({@link #eraseCredentials()}),
 * damit er nicht in der Sitzung liegen bleibt.
 */
public class AngemeldeterBenutzer implements UserDetails, CredentialsContainer, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String benutzername;
    private String passwortHash;
    private final Rolle rolle;
    private final Long kundeId;
    private final boolean aktiv;
    private final LocalDateTime gesperrtBis;

    public AngemeldeterBenutzer(Long id, String benutzername, String passwortHash, Rolle rolle, Long kundeId,
            boolean aktiv, LocalDateTime gesperrtBis) {
        this.id = id;
        this.benutzername = benutzername;
        this.passwortHash = passwortHash;
        this.rolle = rolle;
        this.kundeId = kundeId;
        this.aktiv = aktiv;
        this.gesperrtBis = gesperrtBis;
    }

    public static AngemeldeterBenutzer von(Benutzer benutzer) {
        return new AngemeldeterBenutzer(benutzer.getId(), benutzer.getBenutzername(), benutzer.getPasswortHash(),
                benutzer.getRolle(), benutzer.getKundeId(), benutzer.isAktiv(), benutzer.getGesperrtBis());
    }

    public Long getId() {
        return id;
    }

    public Rolle getRolle() {
        return rolle;
    }

    public Long getKundeId() {
        return kundeId;
    }

    /** ROLE_VERWALTUNG bzw. ROLE_KUNDE - fuer hasRole(...) in Ticket 2. */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rolle.name()));
    }

    @Override
    public String getPassword() {
        return passwortHash;
    }

    @Override
    public String getUsername() {
        return benutzername;
    }

    @Override
    public boolean isEnabled() {
        return aktiv;
    }

    @Override
    public boolean isAccountNonLocked() {
        return gesperrtBis == null || !gesperrtBis.isAfter(LocalDateTime.now());
    }

    @Override
    public void eraseCredentials() {
        passwortHash = null;
    }

    /**
     * Gleich = dasselbe Benutzerkonto. Das SessionRegistry ordnet die Sitzungen ueber equals/hashCode
     * ihrem Benutzer zu - so lassen sich alle Sitzungen eines Kontos gemeinsam beenden (SitzungsVerwaltung).
     */
    @Override
    public boolean equals(Object anderes) {
        return this == anderes
                || anderes instanceof AngemeldeterBenutzer benutzer && id != null && id.equals(benutzer.id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }

    @Override
    public String toString() {
        return "AngemeldeterBenutzer[id=" + id + ", benutzername=" + benutzername + ", rolle=" + rolle + "]";
    }
}
