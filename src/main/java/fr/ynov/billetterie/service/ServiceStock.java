package fr.ynov.billetterie.service;

import java.time.Instant;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutEvenement;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * ======================================================================
 *  COEUR TECHNIQUE DU PROJET : garantir qu'on ne vend jamais plus de
 *  places que disponibles, meme sous requetes concurrentes.
 * ======================================================================
 *
 * Principe : le stock n'est JAMAIS modifie par un cycle
 * "lire en memoire -> decrementer en Java -> sauvegarder",
 * qui laisse une fenetre entre la lecture et l'ecriture (lost update).
 *
 * On utilise a la place findAndModify, qui compile cote serveur MongoDB en
 * findAndModify / $inc conditionnel. MongoDB garantit l'atomicite des
 * operations sur un document unique : le filtre (placesRestantes >= 1)
 * et la mutation ($inc -1) sont evalues sous le meme verrou de document.
 *
 * Consequence : sur N requetes simultanees pour la derniere place,
 * exactement une recoit le document mis a jour, les autres recoivent null.
 * Aucune transaction multi-documents n'est necessaire pour ce cas.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceStock {

    private final MongoTemplate mongoTemplate;

    /**
     * Retire une place du stock si et seulement si l'evenement est ouvert,
     * a venir, et dispose d'au moins une place.
     *
     * @return l'evenement mis a jour, ou null si aucune place n'a pu etre retiree.
     */
    public Evenement reserverUnePlace(String evenementId) {
        Query requete = new Query(Criteria.where("_id").is(evenementId)
                .and("statut").is(StatutEvenement.OUVERT)
                .and("dateDebut").gt(Instant.now())
                .and("placesRestantes").gte(1));

        Update mutation = new Update()
                .inc("placesRestantes", -1)
                .inc("version", 1);

        Evenement evenement = mongoTemplate.findAndModify(requete, mutation,
                FindAndModifyOptions.options().returnNew(true), Evenement.class);

        if (evenement != null) {
            log.debug("Place retiree du stock : evenement={} restantes={}",
                    evenementId, evenement.getPlacesRestantes());
        }
        return evenement;
    }

    /**
     * Rend une place au stock (reservation expiree, remboursement).
     *
     * Aucune garde "placesRestantes < placesTotal" n'est necessaire ici :
     * l'appelant ne libere une place qu'apres avoir fait basculer le billet
     * correspondant de RESERVE/PAYE vers EXPIRE/REMBOURSE par un findAndModify
     * atomique. Ce basculement ne pouvant reussir qu'une seule fois par billet,
     * chaque place ne peut etre rendue qu'une seule fois.
     */
    public void libererUnePlace(String evenementId) {
        mongoTemplate.updateFirst(
                new Query(Criteria.where("_id").is(evenementId)),
                new Update().inc("placesRestantes", 1).inc("version", 1),
                Evenement.class);

        log.debug("Place rendue au stock : evenement={}", evenementId);
    }

    /**
     * Ajuste la capacite totale d'un evenement de {@code delta} places.
     * Les deux compteurs bougent ensemble dans la meme operation atomique,
     * pour qu'on ne puisse jamais observer un etat incoherent.
     *
     * Le filtre interdit de descendre la capacite en dessous des places
     * deja vendues : si delta est negatif, il faut au moins |delta| places
     * encore disponibles a retirer.
     *
     * @return l'evenement mis a jour, ou null si l'ajustement est impossible.
     */
    public Evenement ajusterCapacite(String evenementId, int delta) {
        Criteria criteres = Criteria.where("_id").is(evenementId);
        if (delta < 0) {
            criteres = criteres.and("placesRestantes").gte(-delta);
        }

        Update mutation = new Update()
                .inc("placesTotal", delta)
                .inc("placesRestantes", delta)
                .inc("version", 1);

        return mongoTemplate.findAndModify(new Query(criteres), mutation,
                FindAndModifyOptions.options().returnNew(true), Evenement.class);
    }
}
