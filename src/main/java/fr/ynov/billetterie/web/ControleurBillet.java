package fr.ynov.billetterie.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.service.ServiceBilletterie;
import fr.ynov.billetterie.web.dto.DemandeReservation;
import fr.ynov.billetterie.web.dto.ReponseBillet;
import fr.ynov.billetterie.web.dto.ReponseReservation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Parcours d'achat cote acheteur.
 *
 * Ces routes sont ouvertes a tout utilisateur authentifie, organisateurs compris :
 * un organisateur reste un etudiant qui peut acheter une place a la soiree d'une
 * autre asso. Les droits specifiques portent sur la gestion, pas sur l'achat.
 */
@RestController
@RequestMapping("/api/billets")
@RequiredArgsConstructor
@Tag(name = "Billets", description = "Reservation, paiement et recuperation des billets")
public class ControleurBillet {

    private final ServiceBilletterie serviceBilletterie;

    @PostMapping("/reservations")
    @Operation(summary = "Reserve une place et prepare le paiement")
    public ResponseEntity<ReponseReservation> reserver(
            @Valid @RequestBody DemandeReservation demande,
            @AuthenticationPrincipal UtilisateurAuthentifie acheteur) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(serviceBilletterie.reserver(demande.evenementId(), acheteur));
    }

    @GetMapping
    @Operation(summary = "Liste les billets de l'utilisateur authentifie")
    public List<ReponseBillet> mesBillets(@AuthenticationPrincipal UtilisateurAuthentifie acheteur) {
        return serviceBilletterie.mesBillets(acheteur.getId())
                .stream()
                .map(ReponseBillet::depuis)
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detail d'un billet dont on est proprietaire")
    public ReponseBillet detail(@PathVariable String id,
                                @AuthenticationPrincipal UtilisateurAuthentifie acheteur) {

        return ReponseBillet.depuis(serviceBilletterie.billetPourProprietaire(id, acheteur));
    }

    /**
     * Telechargement direct du QR code, alternative a l'envoi par email
     * (demande explicitement par le sujet : "email ou telechargement direct").
     */
    @GetMapping(value = "/{id}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "Telecharge le QR code du billet au format PNG")
    public ResponseEntity<byte[]> qrCode(@PathVariable String id,
                                         @AuthenticationPrincipal UtilisateurAuthentifie acheteur) {

        byte[] image = serviceBilletterie.qrCodePour(id, acheteur);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header("Content-Disposition", "inline; filename=\"billet-" + id + ".png\"")
                .header("Cache-Control", "no-store")
                .body(image);
    }

    @PostMapping("/{id}/annulation")
    @Operation(summary = "Annule une reservation non payee et rend la place au stock")
    public ResponseEntity<Void> annuler(@PathVariable String id,
                                        @AuthenticationPrincipal UtilisateurAuthentifie acheteur) {

        serviceBilletterie.annulerReservation(id, acheteur);
        return ResponseEntity.noContent().build();
    }

    /**
     * Confirmation manuelle du paiement, disponible uniquement quand Stripe est
     * desactive (app.stripe.actif=false). Permet de derouler la demo de bout en
     * bout sans webhook ni tunnel vers l'exterieur.
     */
    @PostMapping("/{id}/paiement-simule")
    @Operation(summary = "[Mode demo] Confirme le paiement sans passer par Stripe")
    public ReponseBillet confirmerSimule(@PathVariable String id,
                                         @AuthenticationPrincipal UtilisateurAuthentifie acheteur) {

        serviceBilletterie.confirmerPaiementSimule(id, acheteur);
        return ReponseBillet.depuis(serviceBilletterie.billetPourProprietaire(id, acheteur));
    }
}
