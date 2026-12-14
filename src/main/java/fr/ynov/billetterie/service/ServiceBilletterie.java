package fr.ynov.billetterie.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.depot.BilletDepot;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutBillet;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.web.dto.ReponsePaiement;
import fr.ynov.billetterie.web.dto.ReponseReservation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Orchestration du parcours d'achat : reservation, paiement, livraison du billet,
 * et liberation du stock quand une reservation n'aboutit pas.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceBilletterie {

    public static final String ACTION_RESERVATION = "RESERVATION";
    public static final String ACTION_PAIEMENT = "PAIEMENT";
    public static final String ACTION_ANNULATION = "ANNULATION";
    public static final String ACTION_EXPIRATION = "EXPIRATION_RESERVATION";

    private final BilletDepot billetDepot;
    private final ServiceEvenement serviceEvenement;
    private final ServiceStock serviceStock;
    private final ServicePaiement servicePaiement;
    private final ServiceQrCode serviceQrCode;
    private final ServiceCourriel serviceCourriel;
    private final ServiceJournal journal;
    private final ProprietesApplication proprietes;
    private final MongoTemplate mongoTemplate;

    // ==================================================================
    //  1. Reservation
    // ==================================================================

    /**
     * Reserve une place et prepare le paiement.
     *
     * Sequence :
     *  1. decrement atomique du stock (seule etape sensible a la concurrence) ;
     *  2. creation du billet au statut RESERVE avec une echeance de paiement ;
     *  3. creation de l'intention de paiement chez Stripe.
     *
     * Si une etape posterieure au decrement echoue, la place est immediatement
     * rendue au stock : on ne laisse jamais une place bloquee par une erreur technique.
     */
    public ReponseReservation reserver(String evenementId, UtilisateurAuthentifie acheteur) {

        Evenement evenement = serviceStock.reserverUnePlace(evenementId);

        if (evenement == null) {
            // Le decrement a echoue : on determine pourquoi pour renvoyer une erreur utile.
            throw diagnostiquerEchecReservation(evenementId, acheteur);
        }

        Billet billet;
        try {
            billet = billetDepot.save(Billet.builder()
                    .codeValidation(UUID.randomUUID().toString())
                    .evenementId(evenement.getId())
                    .evenementNom(evenement.getNom())
                    .evenementDateDebut(evenement.getDateDebut())
                    .acheteurId(acheteur.getId())
                    .acheteurEmail(acheteur.getEmail())
                    .acheteurNomComplet(acheteur.getNomComplet())
                    .prixCentimes(evenement.getPrixCentimes())
                    .statut(StatutBillet.RESERVE)
                    .expireLe(Instant.now().plus(proprietes.billetterie().delaiPaiement()))
                    .build());

        } catch (RuntimeException ex) {
            serviceStock.libererUnePlace(evenementId);
            log.error("Creation du billet impossible, place rendue au stock (evenement={})", evenementId, ex);
            throw ex;
        }

        ServicePaiement.ResultatIntention intention;
        try {
            intention = servicePaiement.creerIntention(billet);
        } catch (RuntimeException ex) {
            // Paiement indisponible : on annule proprement la reservation.
            annulerEtLibererSiReserve(billet.getId(), "systeme", ACTION_RESERVATION,
                    Map.of("motif", "ECHEC_CREATION_PAIEMENT"));
            throw ex;
        }

        mongoTemplate.updateFirst(
                new Query(Criteria.where("_id").is(billet.getId())),
                new Update().set("referencePaiement", intention.referencePaiement()),
                Billet.class);
        billet.setReferencePaiement(intention.referencePaiement());

        journal.enregistrer(ACTION_RESERVATION, ServiceJournal.SUCCES, acheteur.getId(),
                evenement.getId(), billet.getId(),
                Map.of("prixCentimes", billet.getPrixCentimes(),
                        "placesRestantes", evenement.getPlacesRestantes(),
                        "referencePaiement", intention.referencePaiement()));

        ReponsePaiement paiement = new ReponsePaiement(
                intention.referencePaiement(), intention.secretClient(),
                billet.getPrixCentimes(), proprietes.stripe().devise(), intention.simule());

        return ReponseReservation.depuis(billet, paiement);
    }

    /** Determine la cause exacte d'un decrement refuse, pour un message d'erreur precis. */
    private ExceptionMetier diagnostiquerEchecReservation(String evenementId, UtilisateurAuthentifie acheteur) {
        Evenement evenement = serviceEvenement.parId(evenementId);

        CodeErreur code;
        if (evenement.getStatut() == StatutEvenement.ANNULE) {
            code = CodeErreur.EVENEMENT_ANNULE;
        } else if (evenement.getStatut() != StatutEvenement.OUVERT) {
            code = CodeErreur.EVENEMENT_NON_OUVERT;
        } else if (evenement.estPasse()) {
            code = CodeErreur.EVENEMENT_PASSE;
        } else {
            code = CodeErreur.PLACES_EPUISEES;
        }

        journal.enregistrer(ACTION_RESERVATION, ServiceJournal.ECHEC, acheteur.getId(),
                evenementId, null, Map.of("motif", code.name()));

        return new ExceptionMetier(code).avec("placesRestantes", evenement.getPlacesRestantes());
    }

    // ==================================================================
    //  2. Paiement
    // ==================================================================

    /**
     * Confirme le paiement d'un billet.
     *
     * Idempotent : la transition RESERVE -> PAYE passe par un findAndModify
     * conditionne au statut RESERVE. Stripe pouvant rejouer un webhook
     * plusieurs fois, seul le premier appel produit un effet ; les suivants
     * ne declenchent ni second email ni double comptabilisation.
     *
     * @return true si ce appel a reellement confirme le billet.
     */
    public boolean confirmerPaiement(String billetId, String referencePaiement) {
        Instant maintenant = Instant.now();

        Query requete = new Query(Criteria.where("_id").is(billetId)
                .and("statut").is(StatutBillet.RESERVE));

        Update mutation = new Update()
                .set("statut", StatutBillet.PAYE)
                .set("payeLe", maintenant)
                .unset("expireLe");

        if (referencePaiement != null) {
            mutation.set("referencePaiement", referencePaiement);
        }

        Billet billet = mongoTemplate.findAndModify(requete, mutation,
                FindAndModifyOptions.options().returnNew(true), Billet.class);

        if (billet == null) {
            Billet existant = billetDepot.findById(billetId).orElse(null);
            log.info("Confirmation ignoree pour le billet {} (statut actuel : {})",
                    billetId, existant == null ? "INTROUVABLE" : existant.getStatut());
            return false;
        }

        journal.enregistrer(ACTION_PAIEMENT, ServiceJournal.SUCCES, billet.getAcheteurId(),
                billet.getEvenementId(), billet.getId(),
                Map.of("montantCentimes", billet.getPrixCentimes(),
                        "referencePaiement", String.valueOf(billet.getReferencePaiement())));

        // La livraison du billet ne doit pas faire echouer la confirmation du paiement.
        try {
            serviceCourriel.envoyerBillet(billet, serviceQrCode.genererPng(serviceQrCode.contenuPour(billet)));
        } catch (RuntimeException ex) {
            log.error("Billet {} paye mais non envoye par email", billet.getId(), ex);
        }

        return true;
    }

    /** Paiement refuse par Stripe : la place repart au stock sans attendre l'echeance. */
    public void signalerEchecPaiement(String billetId, String referencePaiement) {
        annulerEtLibererSiReserve(billetId, "systeme", ACTION_PAIEMENT,
                Map.of("motif", "PAIEMENT_REFUSE", "referencePaiement", String.valueOf(referencePaiement)));
    }

    /** Confirmation manuelle, utilisee uniquement quand Stripe est desactive (demo, tests). */
    public boolean confirmerPaiementSimule(String billetId, UtilisateurAuthentifie acheteur) {
        Billet billet = billetPourProprietaire(billetId, acheteur);

        if (proprietes.stripe().actif()) {
            throw new ExceptionMetier(CodeErreur.ERREUR_PAIEMENT,
                    "Stripe est actif : le paiement doit etre confirme par le webhook");
        }
        if (billet.getStatut() != StatutBillet.RESERVE) {
            throw new ExceptionMetier(billet.getStatut() == StatutBillet.PAYE
                    ? CodeErreur.BILLET_DEJA_PAYE : CodeErreur.BILLET_EXPIRE);
        }

        return confirmerPaiement(billetId, billet.getReferencePaiement());
    }

    // ==================================================================
    //  3. Annulation et expiration
    // ==================================================================

    /** Annulation d'une reservation non payee par son proprietaire. */
    public void annulerReservation(String billetId, UtilisateurAuthentifie acheteur) {
        Billet billet = billetPourProprietaire(billetId, acheteur);

        if (billet.getStatut() != StatutBillet.RESERVE) {
            throw new ExceptionMetier(billet.getStatut() == StatutBillet.PAYE
                    ? CodeErreur.BILLET_DEJA_PAYE : CodeErreur.BILLET_EXPIRE);
        }

        annulerEtLibererSiReserve(billetId, acheteur.getId(), ACTION_ANNULATION,
                Map.of("motif", "ANNULATION_ACHETEUR"));
    }

    /**
     * Job d'expiration des reservations non payees.
     *
     * Sans ce traitement, un acheteur qui abandonne son paiement bloquerait
     * une place indefiniment, et l'evenement afficherait complet a tort.
     */
    @org.springframework.scheduling.annotation.Scheduled(
            fixedDelayString = "${app.billetterie.periode-expiration:PT1M}")
    public void expirerReservationsEchues() {
        List<Billet> echus = billetDepot.findByStatutAndExpireLeBefore(StatutBillet.RESERVE, Instant.now());

        if (echus.isEmpty()) {
            return;
        }

        int liberees = 0;
        for (Billet billet : echus) {
            if (annulerEtLibererSiReserve(billet.getId(), "systeme", ACTION_EXPIRATION,
                    Map.of("motif", "DELAI_PAIEMENT_DEPASSE"))) {
                liberees++;
            }
        }

        log.info("Expiration des reservations : {} place(s) rendue(s) au stock", liberees);
    }

    /**
     * Fait passer un billet de RESERVE a EXPIRE puis rend sa place au stock.
     *
     * Le findAndModify conditionne au statut RESERVE garantit qu'un meme billet
     * ne peut etre annule qu'une seule fois, donc qu'une place n'est jamais
     * rendue deux fois, meme si le job et une annulation manuelle se croisent.
     *
     * @return true si ce appel a bien libere la place.
     */
    private boolean annulerEtLibererSiReserve(String billetId, String auteurId,
                                              String action, Map<String, Object> details) {
        Billet billet = mongoTemplate.findAndModify(
                new Query(Criteria.where("_id").is(billetId).and("statut").is(StatutBillet.RESERVE)),
                new Update().set("statut", StatutBillet.EXPIRE).unset("expireLe"),
                FindAndModifyOptions.options().returnNew(true),
                Billet.class);

        if (billet == null) {
            return false;
        }

        serviceStock.libererUnePlace(billet.getEvenementId());

        journal.enregistrer(action, ServiceJournal.SUCCES, auteurId,
                billet.getEvenementId(), billet.getId(), details);

        return true;
    }

    // ==================================================================
    //  4. Consultation des billets
    // ==================================================================

    public List<Billet> mesBillets(String acheteurId) {
        return billetDepot.findByAcheteurIdOrderByCreeLeDesc(acheteurId);
    }

    public Billet billetPourProprietaire(String billetId, UtilisateurAuthentifie acheteur) {
        Billet billet = billetDepot.findById(billetId)
                .orElseThrow(() -> new ExceptionMetier(CodeErreur.BILLET_INTROUVABLE));

        if (!billet.getAcheteurId().equals(acheteur.getId())) {
            throw new ExceptionMetier(CodeErreur.ACCES_REFUSE);
        }
        return billet;
    }

    /** Image PNG du QR code, uniquement pour un billet paye appartenant a l'appelant. */
    public byte[] qrCodePour(String billetId, UtilisateurAuthentifie acheteur) {
        Billet billet = billetPourProprietaire(billetId, acheteur);

        if (billet.getStatut() != StatutBillet.PAYE && billet.getStatut() != StatutBillet.UTILISE) {
            throw new ExceptionMetier(CodeErreur.BILLET_NON_PAYE).avec("statut", billet.getStatut());
        }

        return serviceQrCode.genererPng(serviceQrCode.contenuPour(billet));
    }
}
