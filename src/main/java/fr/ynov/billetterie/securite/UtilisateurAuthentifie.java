package fr.ynov.billetterie.securite;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import fr.ynov.billetterie.domaine.Role;
import fr.ynov.billetterie.domaine.Utilisateur;
import lombok.Getter;

/**
 * Adaptateur entre le document Utilisateur et le contrat UserDetails de Spring Security.
 */
@Getter
public class UtilisateurAuthentifie implements UserDetails {

    private final String id;
    private final String email;
    private final String nomComplet;
    private final Role role;
    private final String motDePasseHache;
    private final boolean actif;

    public UtilisateurAuthentifie(Utilisateur utilisateur) {
        this.id = utilisateur.getId();
        this.email = utilisateur.getEmail();
        this.nomComplet = utilisateur.getNomComplet();
        this.role = utilisateur.getRole();
        this.motDePasseHache = utilisateur.getMotDePasseHache();
        this.actif = utilisateur.isActif();
    }

    public UtilisateurAuthentifie(String id, String email, Role role) {
        this.id = id;
        this.email = email;
        this.nomComplet = null;
        this.role = role;
        this.motDePasseHache = null;
        this.actif = true;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // Spring Security attend le prefixe ROLE_ pour hasRole(...)
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return motDePasseHache;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return actif;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return actif;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
}
