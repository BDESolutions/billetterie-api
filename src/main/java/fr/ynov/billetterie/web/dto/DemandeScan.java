package fr.ynov.billetterie.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * @param code contenu brut lu dans le QR code
 */
public record DemandeScan(

        @NotBlank(message = "Le code du billet est obligatoire")
        String code) {
}
