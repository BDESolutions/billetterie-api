package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.StatutBillet;

/**
 * Billet tel que son proprietaire le voit.
 * Le code de validation n'est expose que lorsque le billet est reellement
 * utilisable : inutile de divulguer un code pour une reservation non payee.
 */
public record ReponseBillet(String id, String codeValidation, String evenementId, String evenementNom,
                            Instant evenementDateDebut, long prixCentimes, StatutBillet statut,
                            Instant payeLe, Instant scanneLe, Instant expireLe,
                            String urlQrCode) {

    public static ReponseBillet depuis(Billet billet) {
        boolean utilisable = billet.getStatut() == StatutBillet.PAYE
                || billet.getStatut() == StatutBillet.UTILISE;

        return new ReponseBillet(
                billet.getId(),
                utilisable ? billet.getCodeValidation() : null,
                billet.getEvenementId(),
                billet.getEvenementNom(),
                billet.getEvenementDateDebut(),
                billet.getPrixCentimes(),
                billet.getStatut(),
                billet.getPayeLe(),
                billet.getScanneLe(),
                billet.getExpireLe(),
                utilisable ? "/api/billets/" + billet.getId() + "/qrcode" : null);
    }
}
