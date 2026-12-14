package fr.ynov.billetterie.domaine;

/**
 * Les deux roles du systeme.
 * Spring Security attend le prefixe ROLE_ : il est ajoute dans UtilisateurDetails.
 */
public enum Role {
    /** Cree et gere ses evenements, consulte les inscrits et les statistiques, scanne les billets. */
    ORGANISATEUR,
    /** Achete des billets. */
    ACHETEUR
}
