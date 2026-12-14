package fr.ynov.billetterie.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.depot.BilletDepot;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutBillet;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.web.dto.ReponseScan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controle des billets a l'entree.
 *
 * Choix d'API : le endpoint repond toujours 200 avec un booleen "valide" et un
 * motif de refus. A la porte, l'agent a besoin d'un verdict immediat et du
 * motif affichable, pas d'un code HTTP a interpreter. Les seules vraies erreurs
 * HTTP sont les problemes de droits (403), qui relevent de la configuration du
 * poste de controle et non du billet presente.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceScan {

    public static final String ACTION_SCAN = "SCAN";

    private final BilletDepot billetDepot;
    private final ServiceEvenement serviceEvenement;
    private final ServiceQrCode serviceQrCode;
    private final ServiceJournal journal;
    private final MongoTemplate mongoTemplate;

    public ReponseScan scanner(String contenuQrCode, UtilisateurAuthentifie agent) {

        // 1. Signature : un code fabrique est rejete sans toucher la base.
        String code;
        try {
            code = serviceQrCode.extraireCodeVerifie(contenuQrCode);
        } catch (ExceptionMetier ex) {
            journal.enregistrer(ACTION_SCAN, ServiceJournal.ECHEC, agent.getId(), null, null,
                    Map.of("motif", CodeErreur.CODE_VALIDATION_INVALIDE.name()));
            return ReponseScan.refuse(CodeErreur.CODE_VALIDATION_INVALIDE.name(),
                    "Ce QR code n'a pas ete emis par la billetterie", null, null, null);
        }

        // 2. Existence du billet.
        Billet billet = billetDepot.findByCodeValidation(code).orElse(null);
        if (billet == null) {
            journal.enregistrer(ACTION_SCAN, ServiceJournal.ECHEC, agent.getId(), null, null,
                    Map.of("motif", CodeErreur.BILLET_INTROUVABLE.name()));
            return ReponseScan.refuse(CodeErreur.BILLET_INTROUVABLE.name(),
                    "Billet inconnu", null, null, null);
        }

        // 3. Droits : seul l'organisateur de l'evenement peut scanner ses billets.
        //    Verifie avant toute mutation, pour ne pas consommer un billet par erreur.
        Evenement evenement = serviceEvenement.parId(billet.getEvenementId());
        if (!evenement.getOrganisateurId().equals(agent.getId())) {
            journal.enregistrer(ACTION_SCAN, ServiceJournal.ECHEC, agent.getId(),
                    evenement.getId(), billet.getId(),
                    Map.of("motif", CodeErreur.ACCES_REFUSE.name()));
            throw new ExceptionMetier(CodeErreur.ACCES_REFUSE,
                    "Vous n'etes pas l'organisateur de cet evenement");
        }

        if (evenement.getStatut() == StatutEvenement.ANNULE) {
            journal.enregistrer(ACTION_SCAN, ServiceJournal.ECHEC, agent.getId(),
                    evenement.getId(), billet.getId(),
                    Map.of("motif", CodeErreur.EVENEMENT_ANNULE.name()));
            return ReponseScan.refuse(CodeErreur.EVENEMENT_ANNULE.name(),
                    "Cet evenement a ete annule", billet.getAcheteurNomComplet(),
                    evenement.getNom(), null);
        }

        // 4. Consommation atomique : PAYE -> UTILISE.
        //    Deux scans simultanes du meme billet ne peuvent pas reussir tous les deux :
        //    le filtre sur statut=PAYE et la mutation sont evalues sous le meme
        //    verrou de document cote MongoDB.
        Instant maintenant = Instant.now();

        Billet consomme = mongoTemplate.findAndModify(
                new Query(Criteria.where("codeValidation").is(code)
                        .and("statut").is(StatutBillet.PAYE)),
                new Update()
                        .set("statut", StatutBillet.UTILISE)
                        .set("scanneLe", maintenant)
                        .set("scannePar", agent.getId()),
                FindAndModifyOptions.options().returnNew(true),
                Billet.class);

        if (consomme != null) {
            journal.enregistrer(ACTION_SCAN, ServiceJournal.SUCCES, agent.getId(),
                    evenement.getId(), consomme.getId(),
                    Map.of("titulaire", String.valueOf(consomme.getAcheteurEmail())));

            return ReponseScan.accepte(consomme.getAcheteurNomComplet(),
                    evenement.getNom(), consomme.getScanneLe());
        }

        // 5. Le billet existait mais n'etait pas consommable : on relit son etat
        //    pour donner le motif exact a l'agent.
        return refuserSelonStatut(code, billet, evenement, agent);
    }

    private ReponseScan refuserSelonStatut(String code, Billet billetInitial,
                                           Evenement evenement, UtilisateurAuthentifie agent) {

        Billet billet = billetDepot.findByCodeValidation(code).orElse(billetInitial);

        CodeErreur motif;
        String message;
        Instant horodatage = null;

        switch (billet.getStatut()) {
            case UTILISE -> {
                motif = CodeErreur.BILLET_DEJA_SCANNE;
                horodatage = billet.getScanneLe();
                message = "Billet deja utilise" + (horodatage == null ? "" : " le " + horodatage);
            }
            case RESERVE -> {
                motif = CodeErreur.BILLET_NON_PAYE;
                message = "Billet reserve mais non paye";
            }
            case EXPIRE -> {
                motif = CodeErreur.BILLET_EXPIRE;
                message = "Reservation expiree, billet non valide";
            }
            case REMBOURSE -> {
                motif = CodeErreur.BILLET_REMBOURSE;
                message = "Billet rembourse, entree refusee";
            }
            default -> {
                motif = CodeErreur.BILLET_NON_PAYE;
                message = "Billet non valide";
            }
        }

        journal.enregistrer(ACTION_SCAN, ServiceJournal.ECHEC, agent.getId(),
                evenement.getId(), billet.getId(),
                Map.of("motif", motif.name(), "statutBillet", billet.getStatut().name()));

        return ReponseScan.refuse(motif.name(), message, billet.getAcheteurNomComplet(),
                evenement.getNom(), horodatage);
    }
}
