package fr.ynov.billetterie.depot;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutEvenement;

public interface EvenementDepot extends MongoRepository<Evenement, String> {

    /** Catalogue public : evenements ouverts a la vente dont la date n'est pas passee. */
    Page<Evenement> findByStatutAndDateDebutAfterOrderByDateDebutAsc(
            StatutEvenement statut, Instant maintenant, Pageable pagination);

    List<Evenement> findByOrganisateurIdOrderByDateDebutDesc(String organisateurId);
}
