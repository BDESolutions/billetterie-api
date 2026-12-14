package fr.ynov.billetterie.service;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.depot.BilletDepot;
import fr.ynov.billetterie.depot.EvenementDepot;
import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutBillet;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.web.dto.DemandeEvenement;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceEvenement {

    private final EvenementDepot evenementDepot;
    private final BilletDepot billetDepot;
    private final ServiceStock serviceStock;
    private final MongoTemplate mongoTemplate;

    // ------------------------------------------------------------------
    // Lecture
    // ------------------------------------------------------------------

    /** Catalogue public : uniquement les evenements ouverts a la vente et a venir. */
    public Page<Evenement> catalogePublic(Pageable pagination) {
        return evenementDepot.findByStatutAndDateDebutAfterOrderByDateDebutAsc(
                StatutEvenement.OUVERT, Instant.now(), pagination);
    }

    public Evenement parId(String id) {
        return evenementDepot.findById(id)
                .orElseThrow(() -> new ExceptionMetier(CodeErreur.EVENEMENT_INTROUVABLE));
    }

    /** Charge un evenement en verifiant que l'appelant en est bien l'organisateur. */
    public Evenement parIdPourOrganisateur(String id, String organisateurId) {
        Evenement evenement = parId(id);
        if (!evenement.getOrganisateurId().equals(organisateurId)) {
            throw new ExceptionMetier(CodeErreur.ACCES_REFUSE);
        }
        return evenement;
    }

    public List<Evenement> mesEvenements(String organisateurId) {
        return evenementDepot.findByOrganisateurIdOrderByDateDebutDesc(organisateurId);
    }

    // ------------------------------------------------------------------
    // Ecriture
    // ------------------------------------------------------------------

    public Evenement creer(DemandeEvenement demande, String organisateurId) {
        return evenementDepot.save(Evenement.builder()
                .nom(demande.nom().trim())
                .description(demande.description())
                .dateDebut(demande.dateDebut())
                .lieu(demande.lieu().trim())
                .prixCentimes(demande.prixCentimes())
                .placesTotal(demande.placesTotal())
                .placesRestantes(demande.placesTotal())
                .statut(StatutEvenement.BROUILLON)
                .organisateurId(organisateurId)
                .version(0L)
                .build());
    }

    /**
     * Modifie un evenement existant.
     *
     * Important : on n'ecrit jamais le document entier (pas de save() sur un objet
     * charge en memoire), car cela ecraserait un placesRestantes modifie entre-temps
     * par une reservation concurrente. On applique uniquement des $set cibles sur les
     * champs editables, et la capacite passe par l'operation atomique dediee.
     */
    public Evenement modifier(String id, DemandeEvenement demande, String organisateurId) {
        Evenement existant = parIdPourOrganisateur(id, organisateurId);

        if (existant.getStatut() == StatutEvenement.ANNULE) {
            throw new ExceptionMetier(CodeErreur.EVENEMENT_ANNULE);
        }

        int delta = demande.placesTotal() - existant.getPlacesTotal();
        if (delta != 0) {
            Evenement apresAjustement = serviceStock.ajusterCapacite(id, delta);
            if (apresAjustement == null) {
                long vendues = billetDepot.countByEvenementIdAndStatutIn(id,
                        List.of(StatutBillet.RESERVE, StatutBillet.PAYE, StatutBillet.UTILISE));
                throw new ExceptionMetier(CodeErreur.CAPACITE_INFERIEURE_AUX_VENTES)
                        .avec("placesDejaVendues", vendues)
                        .avec("capaciteDemandee", demande.placesTotal());
            }
        }

        Update mutation = new Update()
                .set("nom", demande.nom().trim())
                .set("description", demande.description())
                .set("dateDebut", demande.dateDebut())
                .set("lieu", demande.lieu().trim())
                .set("prixCentimes", demande.prixCentimes())
                .set("modifieLe", Instant.now())
                .inc("version", 1);

        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(id)), mutation, Evenement.class);

        return parId(id);
    }

    /** Transitions de statut : BROUILLON -> OUVERT -> CLOTURE, et ANNULE a tout moment. */
    public Evenement changerStatut(String id, StatutEvenement nouveauStatut, String organisateurId) {
        Evenement evenement = parIdPourOrganisateur(id, organisateurId);

        if (nouveauStatut == StatutEvenement.OUVERT && evenement.estPasse()) {
            throw new ExceptionMetier(CodeErreur.EVENEMENT_PASSE);
        }

        mongoTemplate.updateFirst(
                new Query(Criteria.where("_id").is(id)),
                new Update().set("statut", nouveauStatut).set("modifieLe", Instant.now()).inc("version", 1),
                Evenement.class);

        return parId(id);
    }

    /**
     * Suppression definitive, refusee des qu'un billet a ete vendu :
     * on ne supprime pas un evenement dont des acheteurs detiennent des billets.
     * Pour ces cas, l'organisateur doit passer l'evenement en ANNULE.
     */
    public void supprimer(String id, String organisateurId) {
        parIdPourOrganisateur(id, organisateurId);

        long billetsActifs = billetDepot.countByEvenementIdAndStatutIn(id,
                List.of(StatutBillet.RESERVE, StatutBillet.PAYE, StatutBillet.UTILISE));

        if (billetsActifs > 0) {
            throw new ExceptionMetier(CodeErreur.SUPPRESSION_IMPOSSIBLE_BILLETS_VENDUS)
                    .avec("billetsActifs", billetsActifs);
        }

        evenementDepot.deleteById(id);
    }
}
