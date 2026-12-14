package fr.ynov.billetterie.erreur;

import org.springframework.http.HttpStatus;

/**
 * Catalogue des erreurs metier de l'API.
 * Chaque cas porte un code stable (expose au client, utilisable par le front
 * pour afficher un message traduit) et le statut HTTP correspondant.
 */
public enum CodeErreur {

    // --- Authentification et droits ---
    EMAIL_DEJA_UTILISE(HttpStatus.CONFLICT, "Un compte existe deja avec cet email"),
    IDENTIFIANTS_INVALIDES(HttpStatus.UNAUTHORIZED, "Email ou mot de passe incorrect"),
    COMPTE_DESACTIVE(HttpStatus.FORBIDDEN, "Ce compte est desactive"),
    JETON_INVALIDE(HttpStatus.UNAUTHORIZED, "Jeton d'authentification invalide ou expire"),
    ACCES_REFUSE(HttpStatus.FORBIDDEN, "Vous n'avez pas les droits sur cette ressource"),

    // --- Evenements ---
    EVENEMENT_INTROUVABLE(HttpStatus.NOT_FOUND, "Evenement introuvable"),
    EVENEMENT_NON_OUVERT(HttpStatus.CONFLICT, "Cet evenement n'est pas ouvert a la vente"),
    EVENEMENT_PASSE(HttpStatus.CONFLICT, "Cet evenement est deja passe"),
    EVENEMENT_ANNULE(HttpStatus.CONFLICT, "Cet evenement a ete annule"),
    CAPACITE_INFERIEURE_AUX_VENTES(HttpStatus.CONFLICT,
            "La capacite ne peut pas etre reduite en dessous du nombre de places deja vendues"),
    SUPPRESSION_IMPOSSIBLE_BILLETS_VENDUS(HttpStatus.CONFLICT,
            "Impossible de supprimer un evenement qui a deja des billets vendus"),

    // --- Billetterie ---
    PLACES_EPUISEES(HttpStatus.CONFLICT, "Il n'y a plus de places disponibles pour cet evenement"),
    BILLET_INTROUVABLE(HttpStatus.NOT_FOUND, "Billet introuvable"),
    BILLET_NON_PAYE(HttpStatus.CONFLICT, "Ce billet n'a pas ete paye"),
    BILLET_DEJA_PAYE(HttpStatus.CONFLICT, "Ce billet a deja ete paye"),
    BILLET_DEJA_SCANNE(HttpStatus.CONFLICT, "Ce billet a deja ete utilise"),
    BILLET_EXPIRE(HttpStatus.CONFLICT, "Cette reservation a expire"),
    BILLET_REMBOURSE(HttpStatus.CONFLICT, "Ce billet a ete rembourse"),
    CODE_VALIDATION_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Code de billet invalide"),

    // --- Paiement ---
    ERREUR_PAIEMENT(HttpStatus.BAD_GATEWAY, "Le prestataire de paiement a refuse la demande"),
    SIGNATURE_WEBHOOK_INVALIDE(HttpStatus.BAD_REQUEST, "Signature du webhook invalide"),

    // --- Generique ---
    DONNEES_INVALIDES(HttpStatus.BAD_REQUEST, "Les donnees envoyees sont invalides"),
    ERREUR_INTERNE(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue");

    private final HttpStatus statut;
    private final String libelle;

    CodeErreur(HttpStatus statut, String libelle) {
        this.statut = statut;
        this.libelle = libelle;
    }

    public HttpStatus statut() {
        return statut;
    }

    public String libelle() {
        return libelle;
    }
}
