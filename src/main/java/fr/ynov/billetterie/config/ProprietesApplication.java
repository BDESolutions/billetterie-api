package fr.ynov.billetterie.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration applicative, typee et validee au demarrage.
 * Toutes les valeurs sensibles viennent de variables d'environnement (voir application.yml).
 */
@ConfigurationProperties(prefix = "app")
public record ProprietesApplication(
        Jwt jwt,
        Billetterie billetterie,
        Stripe stripe,
        Courriel courriel,
        Amorce amorce,
        List<String> originesAutorisees) {

    /**
     * @param secret   cle HMAC du jeton, 32 caracteres minimum
     * @param validite duree de vie du jeton d'acces
     */
    public record Jwt(String secret, Duration validite) {
    }

    /**
     * @param secretSignature cle HMAC qui signe le contenu des QR codes
     * @param delaiPaiement   delai accorde pour payer avant liberation de la place
     * @param urlPublique     base d'URL utilisee dans les emails
     */
    public record Billetterie(String secretSignature, Duration delaiPaiement,
                              Duration periodeExpiration, String urlPublique) {
    }

    /**
     * @param actif         false pour simuler le paiement sans appeler Stripe (tests, demo hors-ligne)
     * @param clePrivee     cle secrete Stripe (sk_test_... en mode test)
     * @param secretWebhook secret de signature du webhook (whsec_...)
     * @param devise        code ISO de la devise
     */
    public record Stripe(boolean actif, String clePrivee, String secretWebhook, String devise) {
    }

    /**
     * @param actif      false pour journaliser l'email au lieu de l'envoyer
     * @param expediteur adresse d'expedition
     */
    public record Courriel(boolean actif, String expediteur) {
    }

    /**
     * @param actif cree un jeu de donnees de demonstration au demarrage si la base est vide
     */
    public record Amorce(boolean actif) {
    }
}
