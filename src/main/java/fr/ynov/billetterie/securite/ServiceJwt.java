package fr.ynov.billetterie.securite;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.domaine.Utilisateur;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

/**
 * Fabrique et verifie les jetons JWT (HS256).
 * Le jeton porte l'identifiant utilisateur en sujet et son role en claim,
 * ce qui evite un acces en base a chaque requete.
 */
@Service
@Slf4j
public class ServiceJwt {

    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_EMAIL = "email";

    private final SecretKey cle;
    private final java.time.Duration validite;

    public ServiceJwt(ProprietesApplication proprietes) {
        this.cle = Keys.hmacShaKeyFor(proprietes.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.validite = proprietes.jwt().validite();
    }

    public String genererJeton(Utilisateur utilisateur) {
        Instant maintenant = Instant.now();
        return Jwts.builder()
                .subject(utilisateur.getId())
                .claim(CLAIM_EMAIL, utilisateur.getEmail())
                .claim(CLAIM_ROLE, utilisateur.getRole().name())
                .issuedAt(Date.from(maintenant))
                .expiration(Date.from(maintenant.plus(validite)))
                .signWith(cle)
                .compact();
    }

    /**
     * @return les claims si la signature et la date d'expiration sont valides, null sinon.
     */
    public Claims lireClaims(String jeton) {
        try {
            return Jwts.parser()
                    .verifyWith(cle)
                    .build()
                    .parseSignedClaims(jeton)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Jeton rejete : {}", ex.getMessage());
            return null;
        }
    }

    public long dureeValiditeSecondes() {
        return validite.toSeconds();
    }
}
