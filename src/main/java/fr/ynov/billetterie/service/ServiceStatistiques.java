package fr.ynov.billetterie.service;

import java.util.Comparator;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.depot.BilletDepot;
import fr.ynov.billetterie.depot.JournalActionDepot;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.JournalAction;
import fr.ynov.billetterie.domaine.StatutBillet;
import fr.ynov.billetterie.web.dto.ReponseInscrit;
import fr.ynov.billetterie.web.dto.ReponseStatistiques;
import lombok.RequiredArgsConstructor;

/**
 * Tableau de bord de l'organisateur : inscrits, remplissage, revenus, presence.
 */
@Service
@RequiredArgsConstructor
public class ServiceStatistiques {

    private static final List<StatutBillet> STATUTS_VENDUS =
            List.of(StatutBillet.PAYE, StatutBillet.UTILISE);

    private final BilletDepot billetDepot;
    private final JournalActionDepot journalDepot;
    private final ServiceEvenement serviceEvenement;

    /**
     * Liste des inscrits : billets payes, utilises, et reservations en cours
     * (utile a l'organisateur pour anticiper les places encore susceptibles de se liberer).
     */
    public List<ReponseInscrit> inscrits(String evenementId, String organisateurId) {
        serviceEvenement.parIdPourOrganisateur(evenementId, organisateurId);

        return billetDepot.findByEvenementIdAndStatutIn(evenementId,
                        List.of(StatutBillet.RESERVE, StatutBillet.PAYE, StatutBillet.UTILISE))
                .stream()
                .sorted(Comparator.comparing(Billet::getCreeLe,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ReponseInscrit::depuis)
                .toList();
    }

    public ReponseStatistiques statistiques(String evenementId, String organisateurId) {
        Evenement evenement = serviceEvenement.parIdPourOrganisateur(evenementId, organisateurId);

        List<Billet> vendus = billetDepot.findByEvenementIdAndStatutIn(evenementId, STATUTS_VENDUS);

        long placesVendues = vendus.size();
        long placesReservees = billetDepot.countByEvenementIdAndStatut(evenementId, StatutBillet.RESERVE);
        long billetsScannes = billetDepot.countByEvenementIdAndStatut(evenementId, StatutBillet.UTILISE);

        // Revenus calcules sur le prix fige dans chaque billet, pas sur le prix
        // courant de l'evenement : un changement de tarif ne doit pas reecrire l'historique.
        long revenus = vendus.stream().mapToLong(Billet::getPrixCentimes).sum();

        double tauxRemplissage = evenement.getPlacesTotal() == 0
                ? 0d
                : arrondir(placesVendues * 100d / evenement.getPlacesTotal());

        double tauxPresence = placesVendues == 0
                ? 0d
                : arrondir(billetsScannes * 100d / placesVendues);

        return new ReponseStatistiques(
                evenement.getId(), evenement.getNom(), evenement.getPlacesTotal(),
                evenement.getPlacesRestantes(), placesVendues, placesReservees,
                tauxRemplissage, revenus, billetsScannes, tauxPresence);
    }

    /** Extrait du journal d'audit pour un evenement, du plus recent au plus ancien. */
    public List<JournalAction> journal(String evenementId, String organisateurId, int limite) {
        serviceEvenement.parIdPourOrganisateur(evenementId, organisateurId);
        return journalDepot.findByEvenementIdOrderByHorodatageDesc(
                evenementId, PageRequest.of(0, Math.clamp(limite, 1, 500)));
    }

    private static double arrondir(double valeur) {
        return Math.round(valeur * 10d) / 10d;
    }
}
