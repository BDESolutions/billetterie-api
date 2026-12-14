package fr.ynov.billetterie.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.stripe.Stripe;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import com.stripe.param.PaymentIntentCreateParams;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Integration Stripe en mode test.
 *
 * Deux modes, pilotes par app.stripe.actif :
 * - true  : appels reels a l'API Stripe (cles sk_test_..., cartes de test 4242...)
 * - false : paiement simule, utile pour les tests automatises et pour demontrer
 *           le parcours complet sans dependance reseau le jour de la soutenance.
 *
 * La cle secrete ne quitte jamais le serveur : le front ne recoit que le
 * client_secret du PaymentIntent, qui ne permet de payer que ce montant precis.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServicePaiement {

    /** Nom de l'evenement Stripe signalant un paiement reussi. */
    public static final String EVENEMENT_PAIEMENT_REUSSI = "payment_intent.succeeded";
    /** Nom de l'evenement Stripe signalant un paiement echoue. */
    public static final String EVENEMENT_PAIEMENT_ECHOUE = "payment_intent.payment_failed";

    private static final String METADONNEE_BILLET = "billetId";

    private final ProprietesApplication proprietes;

    @PostConstruct
    void initialiser() {
        if (proprietes.stripe().actif()) {
            Stripe.apiKey = proprietes.stripe().clePrivee();
            log.info("Stripe active (mode test attendu : cle commencant par sk_test_)");
        } else {
            log.warn("Stripe desactive : les paiements sont simules (app.stripe.actif=false)");
        }
    }

    /**
     * Cree l'intention de paiement associee a un billet reserve.
     * Le lien billet <-> paiement est porte par une metadonnee Stripe,
     * ce qui permet de retrouver le billet a la reception du webhook.
     */
    public ResultatIntention creerIntention(Billet billet) {
        if (!proprietes.stripe().actif()) {
            String reference = "pi_simule_" + UUID.randomUUID().toString().replace("-", "");
            return new ResultatIntention(reference, reference + "_secret", true);
        }

        try {
            PaymentIntentCreateParams parametres = PaymentIntentCreateParams.builder()
                    .setAmount(billet.getPrixCentimes())
                    .setCurrency(proprietes.stripe().devise())
                    .setDescription("Billet " + billet.getEvenementNom())
                    .putMetadata(METADONNEE_BILLET, billet.getId())
                    .putMetadata("evenementId", billet.getEvenementId())
                    .setAutomaticPaymentMethods(
                            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                    .setEnabled(true)
                                    .build())
                    .build();

            PaymentIntent intention = PaymentIntent.create(parametres);
            log.info("PaymentIntent {} cree pour le billet {}", intention.getId(), billet.getId());

            return new ResultatIntention(intention.getId(), intention.getClientSecret(), false);

        } catch (StripeException ex) {
            log.error("Echec de creation du PaymentIntent pour le billet {}", billet.getId(), ex);
            throw new ExceptionMetier(CodeErreur.ERREUR_PAIEMENT, ex.getMessage());
        }
    }

    /**
     * Verifie la signature du webhook et en extrait l'essentiel.
     *
     * Cette verification est la seule authentification du endpoint webhook :
     * sans elle, n'importe qui pourrait declarer un billet comme paye.
     */
    public EvenementPaiement lireWebhook(String charge, String signature) {
        if (!proprietes.stripe().actif()) {
            throw new ExceptionMetier(CodeErreur.SIGNATURE_WEBHOOK_INVALIDE,
                    "Stripe est desactive : le webhook n'est pas accepte dans ce mode");
        }

        Event evenement;
        try {
            evenement = Webhook.constructEvent(charge, signature, proprietes.stripe().secretWebhook());
        } catch (SignatureVerificationException ex) {
            log.warn("Webhook Stripe rejete : signature invalide");
            throw new ExceptionMetier(CodeErreur.SIGNATURE_WEBHOOK_INVALIDE);
        }

        Optional<StripeObject> objet = evenement.getDataObjectDeserializer().getObject();

        if (objet.isPresent() && objet.get() instanceof PaymentIntent intention) {
            return new EvenementPaiement(
                    evenement.getType(),
                    intention.getId(),
                    intention.getMetadata() == null ? null : intention.getMetadata().get(METADONNEE_BILLET));
        }

        // Evenement d'un autre type (facture, litige...) : on l'ignore proprement.
        return new EvenementPaiement(evenement.getType(), null, null);
    }

    /**
     * @param referencePaiement identifiant du PaymentIntent
     * @param secretClient      a transmettre au front
     * @param simule            true si aucun appel reseau n'a eu lieu
     */
    public record ResultatIntention(String referencePaiement, String secretClient, boolean simule) {
    }

    /**
     * @param type              type d'evenement Stripe
     * @param referencePaiement identifiant du PaymentIntent concerne
     * @param billetId          billet lie, lu dans les metadonnees
     */
    public record EvenementPaiement(String type, String referencePaiement, String billetId) {
    }
}
