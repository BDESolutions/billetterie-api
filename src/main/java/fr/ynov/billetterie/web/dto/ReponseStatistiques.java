package fr.ynov.billetterie.web.dto;

/**
 * Tableau de bord d'un evenement.
 *
 * @param placesVendues      billets payes ou deja utilises
 * @param placesReservees    billets en attente de paiement (place bloquee)
 * @param tauxRemplissage    pourcentage de la capacite vendue, arrondi a 0,1 pres
 * @param revenusCentimes    somme des billets effectivement payes
 * @param billetsScannes     billets presentes a l'entree
 * @param tauxPresence       pourcentage des billets vendus qui se sont presentes
 */
public record ReponseStatistiques(String evenementId, String evenementNom, int placesTotal,
                                  int placesRestantes, long placesVendues, long placesReservees,
                                  double tauxRemplissage, long revenusCentimes,
                                  long billetsScannes, double tauxPresence) {
}
