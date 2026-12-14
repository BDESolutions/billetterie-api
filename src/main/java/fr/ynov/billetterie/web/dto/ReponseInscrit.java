package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.StatutBillet;

/**
 * Ligne de la liste des inscrits d'un evenement.
 */
public record ReponseInscrit(String billetId, String nomComplet, String email, StatutBillet statut,
                             long prixCentimes, Instant payeLe, Instant scanneLe, boolean present) {

    public static ReponseInscrit depuis(Billet billet) {
        return new ReponseInscrit(
                billet.getId(), billet.getAcheteurNomComplet(), billet.getAcheteurEmail(),
                billet.getStatut(), billet.getPrixCentimes(), billet.getPayeLe(),
                billet.getScanneLe(), billet.getStatut() == StatutBillet.UTILISE);
    }
}
