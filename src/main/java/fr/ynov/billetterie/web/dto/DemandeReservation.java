package fr.ynov.billetterie.web.dto;

import jakarta.validation.constraints.NotBlank;

public record DemandeReservation(

        @NotBlank(message = "L'identifiant de l'evenement est obligatoire")
        String evenementId) {
}
