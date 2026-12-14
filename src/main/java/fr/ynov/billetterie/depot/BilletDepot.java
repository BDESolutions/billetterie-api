package fr.ynov.billetterie.depot;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.StatutBillet;

public interface BilletDepot extends MongoRepository<Billet, String> {

    Optional<Billet> findByCodeValidation(String codeValidation);

    Optional<Billet> findByReferencePaiement(String referencePaiement);

    List<Billet> findByAcheteurIdOrderByCreeLeDesc(String acheteurId);

    List<Billet> findByEvenementIdAndStatutIn(String evenementId, List<StatutBillet> statuts);

    /** Utilise par le job d'expiration des reservations non payees. */
    List<Billet> findByStatutAndExpireLeBefore(StatutBillet statut, Instant maintenant);

    long countByEvenementIdAndStatut(String evenementId, StatutBillet statut);

    long countByEvenementIdAndStatutIn(String evenementId, List<StatutBillet> statuts);
}
