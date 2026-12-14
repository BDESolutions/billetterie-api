package fr.ynov.billetterie.web.dto;

import java.time.Instant;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DemandeEvenement(

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 150, message = "Le nom ne peut pas depasser 150 caracteres")
        String nom,

        @Size(max = 5000, message = "La description ne peut pas depasser 5000 caracteres")
        String description,

        @NotNull(message = "La date de debut est obligatoire")
        @Future(message = "La date de debut doit etre dans le futur")
        Instant dateDebut,

        @NotBlank(message = "Le lieu est obligatoire")
        @Size(max = 200, message = "Le lieu ne peut pas depasser 200 caracteres")
        String lieu,

        @NotNull(message = "Le prix est obligatoire")
        @Min(value = 0, message = "Le prix ne peut pas etre negatif")
        @Max(value = 1_000_000, message = "Le prix ne peut pas depasser 10 000 euros")
        Long prixCentimes,

        @NotNull(message = "Le nombre de places est obligatoire")
        @Min(value = 1, message = "Il faut au moins une place")
        @Max(value = 100_000, message = "Le nombre de places ne peut pas depasser 100 000")
        Integer placesTotal) {
}
