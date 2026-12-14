package fr.ynov.billetterie.domaine;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Document(collection = "billets")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Billet {

    @Id
    private String id;

    /**
     * Identifiant unique porte par le QR code. Tire aleatoirement (UUID v4),
     * donc non devinable, et unique en base.
     */
    @Indexed(unique = true)
    private String codeValidation;

    @Indexed
    private String evenementId;

    /** Denormalisation volontaire : evite une jointure a l'affichage du billet. */
    private String evenementNom;

    private Instant evenementDateDebut;

    @Indexed
    private String acheteurId;

    private String acheteurEmail;

    private String acheteurNomComplet;

    /** Prix effectivement paye, fige au moment de la reservation. */
    private long prixCentimes;

    @Indexed
    private StatutBillet statut;

    /** Reference Stripe du PaymentIntent, pour le rapprochement comptable. */
    @Indexed
    private String referencePaiement;

    /** Echeance de la reservation : au-dela, la place repart au stock. */
    private Instant expireLe;

    private Instant payeLe;

    /** Horodatage du passage a l'entree. */
    private Instant scanneLe;

    /** Identifiant de l'agent qui a scanne. */
    private String scannePar;

    @CreatedDate
    private Instant creeLe;
}
