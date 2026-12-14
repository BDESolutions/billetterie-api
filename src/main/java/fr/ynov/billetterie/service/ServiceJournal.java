package fr.ynov.billetterie.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.depot.JournalActionDepot;
import fr.ynov.billetterie.domaine.JournalAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Journalisation des actions sensibles (achats, paiements, scans) pour la tracabilite.
 *
 * Deux destinations volontairement redondantes :
 * - la collection journal_actions, interrogeable par l'organisateur ;
 * - les logs applicatifs, qui survivent meme si la base est indisponible.
 *
 * Une panne d'ecriture du journal ne doit jamais faire echouer l'action metier :
 * toutes les methodes avalent leurs exceptions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ServiceJournal {

    public static final String SUCCES = "SUCCES";
    public static final String ECHEC = "ECHEC";

    private final JournalActionDepot journalDepot;

    public void enregistrer(String typeAction, String resultat, String auteurId,
                            String evenementId, String billetId, Map<String, Object> details) {
        Map<String, Object> contexte = details == null ? Map.of() : new LinkedHashMap<>(details);

        log.info("AUDIT type={} resultat={} auteur={} evenement={} billet={} details={}",
                typeAction, resultat, auteurId, evenementId, billetId, contexte);

        try {
            journalDepot.save(JournalAction.builder()
                    .typeAction(typeAction)
                    .resultat(resultat)
                    .auteurId(auteurId == null ? "systeme" : auteurId)
                    .evenementId(evenementId)
                    .billetId(billetId)
                    .horodatage(Instant.now())
                    .details(contexte)
                    .build());
        } catch (RuntimeException ex) {
            log.error("Echec d'ecriture du journal d'audit (action={})", typeAction, ex);
        }
    }

    @Async
    public void enregistrerAsync(String typeAction, String resultat, String auteurId,
                                 String evenementId, String billetId, Map<String, Object> details) {
        enregistrer(typeAction, resultat, auteurId, evenementId, billetId, details);
    }
}
