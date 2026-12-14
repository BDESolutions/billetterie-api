package fr.ynov.billetterie.domaine;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Document(collection = "evenements")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Evenement {

    @Id
    private String id;

    private String nom;

    private String description;

    /** Date et heure de debut. Un evenement passe n'est plus vendable. */
    @Indexed
    private Instant dateDebut;

    private String lieu;

    /** Prix unitaire en centimes : on ne stocke jamais de montant en virgule flottante. */
    private long prixCentimes;

    /** Capacite totale, fixee a la creation. */
    private int placesTotal;

    /**
     * Places encore disponibles. C'est LE champ critique du projet :
     * il n'est jamais modifie par un read-modify-write applicatif,
     * uniquement par un $inc conditionnel atomique (voir StockService).
     */
    private int placesRestantes;

    @Indexed
    private StatutEvenement statut;

    /** Identifiant de l'organisateur proprietaire. */
    @Indexed
    private String organisateurId;

    /** Verrou optimiste : protege les mises a jour de description/prix, pas le stock. */
    @Version
    private Long version;

    @CreatedDate
    private Instant creeLe;

    @LastModifiedDate
    private Instant modifieLe;

    /** Un evenement dont la date de debut est passee. */
    public boolean estPasse() {
        return dateDebut != null && dateDebut.isBefore(Instant.now());
    }

    /** Ouvert a la vente : statut OUVERT, date a venir, stock disponible. */
    public boolean estVendable() {
        return statut == StatutEvenement.OUVERT && !estPasse() && placesRestantes > 0;
    }
}
