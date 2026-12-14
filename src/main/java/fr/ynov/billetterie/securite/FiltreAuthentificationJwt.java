package fr.ynov.billetterie.securite;

import java.io.IOException;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import fr.ynov.billetterie.domaine.Role;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Lit l'en-tete Authorization: Bearer <jeton> et peuple le contexte de securite.
 * Un jeton absent ou invalide n'interrompt pas la chaine : c'est la configuration
 * des autorisations qui decidera si la route exigeait une authentification.
 */
@Component
@RequiredArgsConstructor
public class FiltreAuthentificationJwt extends OncePerRequestFilter {

    private static final String PREFIXE = "Bearer ";

    private final ServiceJwt serviceJwt;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest requete,
                                    @NonNull HttpServletResponse reponse,
                                    @NonNull FilterChain chaine) throws ServletException, IOException {

        String entete = requete.getHeader("Authorization");

        if (entete != null && entete.startsWith(PREFIXE)
                && SecurityContextHolder.getContext().getAuthentication() == null) {

            Claims claims = serviceJwt.lireClaims(entete.substring(PREFIXE.length()).trim());

            if (claims != null) {
                try {
                    UtilisateurAuthentifie utilisateur = new UtilisateurAuthentifie(
                            claims.getSubject(),
                            claims.get("email", String.class),
                            Role.valueOf(claims.get("role", String.class)));

                    var authentification = new UsernamePasswordAuthenticationToken(
                            utilisateur, null, utilisateur.getAuthorities());
                    authentification.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(requete));

                    SecurityContextHolder.getContext().setAuthentication(authentification);
                } catch (IllegalArgumentException | NullPointerException ex) {
                    // Jeton bien signe mais contenu inattendu : on reste anonyme.
                    SecurityContextHolder.clearContext();
                }
            }
        }

        chaine.doFilter(requete, reponse);
    }
}
