package fr.ynov.billetterie.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.service.ServiceBilletterie;
import fr.ynov.billetterie.service.ServicePaiement;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Reception des notifications Stripe.
 *
 * Ce endpoint n'est pas protege par JWT : l'appelant est Stripe, pas un
 * utilisateur. Son authentification repose entierement sur la verification
 * de la signature HMAC de l'en-tete Stripe-Signature.
 *
 * Le corps est recu en texte brut : la signature porte sur les octets exacts
 * envoyes par Stripe, donc toute deserialisation prealable l'invaliderait.
 */
@RestController
@RequestMapping("/api/paiements")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Paiements", description = "Webhook Stripe")
public class ControleurPaiement {

    private final ServicePaiement servicePaiement;
    private final ServiceBilletterie serviceBilletterie;

    @PostMapping("/webhook")
    @Operation(summary = "Recoit les evenements Stripe (paiement reussi ou refuse)")
    public ResponseEntity<String> webhook(@RequestBody String charge,
                                          @RequestHeader("Stripe-Signature") String signature) {

        ServicePaiement.EvenementPaiement evenement = servicePaiement.lireWebhook(charge, signature);

        if (evenement.billetId() == null) {
            log.debug("Webhook Stripe ignore (type={}, pas de billet associe)", evenement.type());
            return ResponseEntity.ok("ignore");
        }

        switch (evenement.type()) {
            case ServicePaiement.EVENEMENT_PAIEMENT_REUSSI -> {
                boolean confirme = serviceBilletterie.confirmerPaiement(
                        evenement.billetId(), evenement.referencePaiement());
                // 200 meme si deja traite : sinon Stripe rejoue indefiniment.
                return ResponseEntity.ok(confirme ? "confirme" : "deja traite");
            }
            case ServicePaiement.EVENEMENT_PAIEMENT_ECHOUE -> {
                serviceBilletterie.signalerEchecPaiement(
                        evenement.billetId(), evenement.referencePaiement());
                return ResponseEntity.ok("echec enregistre");
            }
            default -> {
                log.debug("Type d'evenement Stripe non traite : {}", evenement.type());
                return ResponseEntity.ok("ignore");
            }
        }
    }
}
