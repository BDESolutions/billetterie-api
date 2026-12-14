package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import fr.ynov.billetterie.domaine.Evenement;

/**
 * Vue publique du catalogue : pas d'identifiant d'organisateur,
 * et le stock exact est remplace par un simple indicateur de disponibilite
 * pour ne pas exposer la contenance commerciale de l'asso.
 */
public record ReponseEvenementPublic(String id, String nom, String description, Instant dateDebut,
                                     String lieu, long prixCentimes, boolean placesDisponibles,
                                     int placesRestantes) {

    public static ReponseEvenementPublic depuis(Evenement evenement) {
        return new ReponseEvenementPublic(
                evenement.getId(), evenement.getNom(), evenement.getDescription(),
                evenement.getDateDebut(), evenement.getLieu(), evenement.getPrixCentimes(),
                evenement.getPlacesRestantes() > 0, evenement.getPlacesRestantes());
    }
}
