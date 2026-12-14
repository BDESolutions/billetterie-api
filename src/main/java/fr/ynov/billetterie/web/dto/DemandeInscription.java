package fr.ynov.billetterie.web.dto;

import fr.ynov.billetterie.domaine.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DemandeInscription(

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Format d'email invalide")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 10, message = "Le mot de passe doit faire au moins 10 caracteres")
        String motDePasse,

        @NotBlank(message = "Le nom complet est obligatoire")
        @Size(max = 120, message = "Le nom complet ne peut pas depasser 120 caracteres")
        String nomComplet,

        @NotNull(message = "Le role est obligatoire (ORGANISATEUR ou ACHETEUR)")
        Role role) {
}
