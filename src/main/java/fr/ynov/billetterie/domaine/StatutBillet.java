package fr.ynov.billetterie.domaine;

/**
 * Cycle de vie d'un billet :
 * RESERVE -> PAYE -> UTILISE
 * RESERVE -> EXPIRE (paiement non finalise dans le delai imparti)
 * PAYE    -> REMBOURSE
 */
public enum StatutBillet {
    /** Place retiree du stock, en attente du paiement. */
    RESERVE,
    /** Paiement confirme : le billet est valide a l'entree. */
    PAYE,
    /** Scanne a l'entree, ne peut plus servir. */
    UTILISE,
    /** Reservation abandonnee : la place est retournee au stock. */
    EXPIRE,
    /** Rembourse : la place est retournee au stock. */
    REMBOURSE
}
