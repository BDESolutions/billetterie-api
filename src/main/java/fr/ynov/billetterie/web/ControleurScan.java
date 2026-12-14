package fr.ynov.billetterie.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.ynov.billetterie.securite.UtilisateurAuthentifie;
import fr.ynov.billetterie.service.ServiceScan;
import fr.ynov.billetterie.web.dto.DemandeScan;
import fr.ynov.billetterie.web.dto.ReponseScan;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Poste de controle a l'entree. Reserve au role ORGANISATEUR.
 */
@RestController
@RequestMapping("/api/scan")
@RequiredArgsConstructor
@Tag(name = "Scan", description = "Validation des billets a l'entree")
public class ControleurScan {

    private final ServiceScan serviceScan;

    @PostMapping
    @Operation(summary = "Valide un billet scanne et le marque comme utilise")
    public ReponseScan scanner(@Valid @RequestBody DemandeScan demande,
                               @AuthenticationPrincipal UtilisateurAuthentifie agent) {

        return serviceScan.scanner(demande.code(), agent);
    }
}
