package fr.ynov.billetterie.web.dto;

import jakarta.validation.constraints.NotBlank;

public record DemandeConnexion(

        @NotBlank(message = "L'email est obligatoire")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        String motDePasse) {
}
