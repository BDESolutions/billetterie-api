package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.StatutBillet;

/**
 * Resultat d'une reservation : la place est deja retiree du stock,
 * il reste a payer avant {@code expireLe}.
 */
public record ReponseReservation(String billetId, String evenementId, String evenementNom,
                                 StatutBillet statut, long prixCentimes, Instant expireLe,
                                 ReponsePaiement paiement) {

    public static ReponseReservation depuis(Billet billet, ReponsePaiement paiement) {
        return new ReponseReservation(billet.getId(), billet.getEvenementId(), billet.getEvenementNom(),
                billet.getStatut(), billet.getPrixCentimes(), billet.getExpireLe(), paiement);
    }
}
