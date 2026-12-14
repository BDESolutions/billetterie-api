package fr.ynov.billetterie.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.domaine.JournalAction;
import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.service.ServiceEvenement;
import fr.ynov.billetterie.service.ServiceStatistiques;
import fr.ynov.billetterie.web.dto.ReponseEvenement;
import fr.ynov.billetterie.web.dto.ReponseInscrit;
import fr.ynov.billetterie.web.dto.ReponseStatistiques;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

/**
 * Espace organisateur : ses evenements, ses inscrits, ses statistiques.
 * Toutes les routes exigent le role ORGANISATEUR (voir ConfigurationSecurite)
 * et chaque acces verifie en plus que l'evenement appartient bien a l'appelant.
 */
@RestController
@RequestMapping("/api/organisateur")
@RequiredArgsConstructor
@org.springframework.validation.annotation.Validated
@Tag(name = "Organisateur", description = "Tableau de bord de l'organisateur")
public class ControleurOrganisateur {

    private final ServiceEvenement serviceEvenement;
    private final ServiceStatistiques serviceStatistiques;

    @GetMapping("/evenements")
    @Operation(summary = "Liste les evenements de l'organisateur, tous statuts confondus")
    public List<ReponseEvenement> mesEvenements(
            @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return serviceEvenement.mesEvenements(organisateur.getId())
                .stream()
                .map(ReponseEvenement::depuis)
                .toList();
    }

    @GetMapping("/evenements/{id}/inscrits")
    @Operation(summary = "Liste des inscrits d'un evenement")
    public List<ReponseInscrit> inscrits(@PathVariable String id,
                                         @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return serviceStatistiques.inscrits(id, organisateur.getId());
    }

    @GetMapping("/evenements/{id}/statistiques")
    @Operation(summary = "Taux de remplissage, revenus et billets scannes")
    public ReponseStatistiques statistiques(@PathVariable String id,
                                            @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return serviceStatistiques.statistiques(id, organisateur.getId());
    }

    @GetMapping("/evenements/{id}/journal")
    @Operation(summary = "Journal d'audit de l'evenement (achats, paiements, scans)")
    public List<JournalAction> journal(@PathVariable String id,
                                       @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limite,
                                       @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return serviceStatistiques.journal(id, organisateur.getId(), limite);
    }
}
