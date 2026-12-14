package fr.ynov.billetterie.domaine;

public enum StatutEvenement {
    /** En cours de preparation, invisible du catalogue public. */
    BROUILLON,
    /** Ouvert a la vente et visible publiquement. */
    OUVERT,
    /** Vente arretee manuellement par l'organisateur. */
    CLOTURE,
    /** Annule : les billets ne sont plus valides. */
    ANNULE
}
