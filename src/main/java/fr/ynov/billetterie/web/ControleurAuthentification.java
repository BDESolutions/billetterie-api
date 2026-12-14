package fr.ynov.billetterie.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.service.ServiceAuthentification;
import fr.ynov.billetterie.web.dto.DemandeConnexion;
import fr.ynov.billetterie.web.dto.DemandeInscription;
import fr.ynov.billetterie.web.dto.ReponseJeton;
import fr.ynov.billetterie.web.dto.ReponseUtilisateur;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "Inscription, connexion et profil")
public class ControleurAuthentification {

    private final ServiceAuthentification serviceAuthentification;

    @PostMapping("/inscription")
    @Operation(summary = "Cree un compte et renvoie un jeton JWT")
    public ResponseEntity<ReponseJeton> inscrire(@Valid @RequestBody DemandeInscription demande) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(serviceAuthentification.inscrire(demande));
    }

    @PostMapping("/connexion")
    @Operation(summary = "Authentifie un utilisateur et renvoie un jeton JWT")
    public ReponseJeton connecter(@Valid @RequestBody DemandeConnexion demande) {
        return serviceAuthentification.connecter(demande);
    }

    @GetMapping("/moi")
    @Operation(summary = "Renvoie le profil de l'utilisateur authentifie")
    public ReponseUtilisateur moi(@AuthenticationPrincipal UtilisateurAuthentifie utilisateur) {
        return ReponseUtilisateur.depuis(serviceAuthentification.parId(utilisateur.getId()));
    }
}
