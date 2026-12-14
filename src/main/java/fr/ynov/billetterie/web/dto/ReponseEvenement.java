package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutEvenement;

/**
 * Vue complete d'un evenement, destinee a son organisateur.
 */
public record ReponseEvenement(String id, String nom, String description, Instant dateDebut,
                               String lieu, long prixCentimes, int placesTotal, int placesRestantes,
                               StatutEvenement statut, String organisateurId, Instant creeLe) {

    public static ReponseEvenement depuis(Evenement evenement) {
        return new ReponseEvenement(
                evenement.getId(), evenement.getNom(), evenement.getDescription(),
                evenement.getDateDebut(), evenement.getLieu(), evenement.getPrixCentimes(),
                evenement.getPlacesTotal(), evenement.getPlacesRestantes(), evenement.getStatut(),
                evenement.getOrganisateurId(), evenement.getCreeLe());
    }
}
