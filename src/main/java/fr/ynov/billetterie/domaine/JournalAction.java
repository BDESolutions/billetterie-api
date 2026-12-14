package fr.ynov.billetterie.domaine;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Trace des actions sensibles (achats, paiements, scans).
 * Collection en ecriture seule du point de vue de l'application :
 * aucun service ne modifie ni ne supprime une entree existante.
 */
@Document(collection = "journal_actions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JournalAction {

    @Id
    private String id;

    @Indexed
    private String typeAction;

    @Indexed
    private Instant horodatage;

    /** Auteur de l'action, ou "systeme" pour les traitements automatiques. */
    private String auteurId;

    private String billetId;

    @Indexed
    private String evenementId;

    /** Resultat : SUCCES ou ECHEC, pour pouvoir auditer les tentatives rejetees. */
    private String resultat;

    /** Contexte libre (motif de rejet, montant, adresse IP...). */
    private Map<String, Object> details;
}
