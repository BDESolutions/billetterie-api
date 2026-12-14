package fr.ynov.billetterie.web.dto;

import java.time.Instant;

/**
 * Reponse du poste de controle a l'entree.
 *
 * Volontairement toujours renvoyee en HTTP 200 avec un booleen {@code valide} :
 * a la porte, l'agent a besoin d'une reponse exploitable (vert / rouge) et du
 * motif de refus, pas d'un code d'erreur HTTP a interpreter.
 *
 * @param valide          true uniquement si le billet vient d'etre accepte
 * @param motif           code machine du refus (null si accepte)
 * @param message         message affichable a l'agent
 * @param titulaire       nom du porteur, pour controle visuel
 * @param evenementNom    evenement concerne
 * @param scanneLe        horodatage du scan accepte, ou du scan precedent en cas de doublon
 */
public record ReponseScan(boolean valide, String motif, String message, String titulaire,
                          String evenementNom, Instant scanneLe) {

    public static ReponseScan accepte(String titulaire, String evenementNom, Instant scanneLe) {
        return new ReponseScan(true, null, "Billet valide, entree autorisee",
                titulaire, evenementNom, scanneLe);
    }

    public static ReponseScan refuse(String motif, String message, String titulaire,
                                     String evenementNom, Instant scanneLe) {
        return new ReponseScan(false, motif, message, titulaire, evenementNom, scanneLe);
    }
}
