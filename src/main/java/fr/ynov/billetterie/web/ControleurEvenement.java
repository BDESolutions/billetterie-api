package fr.ynov.billetterie.web;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.service.ServiceEvenement;
import fr.ynov.billetterie.web.dto.DemandeEvenement;
import fr.ynov.billetterie.web.dto.ReponseEvenement;
import fr.ynov.billetterie.web.dto.ReponseEvenementPublic;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/evenements")
@RequiredArgsConstructor
@org.springframework.validation.annotation.Validated
@Tag(name = "Evenements", description = "Catalogue public et gestion par l'organisateur")
public class ControleurEvenement {

    private final ServiceEvenement serviceEvenement;

    // ---------------- Lecture publique ----------------

    @GetMapping
    @Operation(summary = "Liste publique des evenements ouverts a la vente")
    public Page<ReponseEvenementPublic> catalogue(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {

        return serviceEvenement.catalogePublic(PageRequest.of(page, taille))
                .map(ReponseEvenementPublic::depuis);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detail public d'un evenement")
    public ReponseEvenementPublic detail(@PathVariable String id) {
        Evenement evenement = serviceEvenement.parId(id);

        // Un brouillon ou un evenement annule n'est pas visible publiquement :
        // on renvoie 404 plutot que 403, pour ne pas confirmer son existence.
        if (evenement.getStatut() == StatutEvenement.BROUILLON
                || evenement.getStatut() == StatutEvenement.ANNULE) {
            throw new ExceptionMetier(CodeErreur.EVENEMENT_INTROUVABLE);
        }

        return ReponseEvenementPublic.depuis(evenement);
    }

    // ---------------- Gestion par l'organisateur ----------------

    @PostMapping
    @Operation(summary = "Cree un evenement (statut initial BROUILLON)")
    public ResponseEntity<ReponseEvenement> creer(
            @Valid @RequestBody DemandeEvenement demande,
            @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        Evenement evenement = serviceEvenement.creer(demande, organisateur.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ReponseEvenement.depuis(evenement));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifie un evenement dont on est l'organisateur")
    public ReponseEvenement modifier(@PathVariable String id,
                                     @Valid @RequestBody DemandeEvenement demande,
                                     @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return ReponseEvenement.depuis(serviceEvenement.modifier(id, demande, organisateur.getId()));
    }

    @PutMapping("/{id}/statut")
    @Operation(summary = "Ouvre, cloture ou annule la vente")
    public ReponseEvenement changerStatut(@PathVariable String id,
                                          @RequestParam StatutEvenement statut,
                                          @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        return ReponseEvenement.depuis(serviceEvenement.changerStatut(id, statut, organisateur.getId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprime un evenement sans billet vendu")
    public ResponseEntity<Void> supprimer(@PathVariable String id,
                                          @AuthenticationPrincipal UtilisateurAuthentifie organisateur) {

        serviceEvenement.supprimer(id, organisateur.getId());
        return ResponseEntity.noContent().build();
    }
}
