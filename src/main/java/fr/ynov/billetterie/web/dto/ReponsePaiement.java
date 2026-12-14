package fr.ynov.billetterie.web.dto;

/**
 * Informations necessaires au front pour finaliser le paiement avec Stripe.js.
 *
 * @param referencePaiement identifiant du PaymentIntent cote Stripe
 * @param secretClient      client_secret a passer a Stripe.js (jamais la cle secrete du compte)
 * @param montantCentimes   montant a regler
 * @param devise            code ISO de la devise
 * @param simule            true quand Stripe est desactive (demo hors-ligne)
 */
public record ReponsePaiement(String referencePaiement, String secretClient, long montantCentimes,
                              String devise, boolean simule) {
}
