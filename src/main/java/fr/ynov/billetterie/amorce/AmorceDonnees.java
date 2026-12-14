package fr.ynov.billetterie.amorce;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.depot.EvenementDepot;
import fr.ynov.billetterie.depot.UtilisateurDepot;
import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.Role;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.domaine.Utilisateur;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Jeu de donnees de demonstration, cree au demarrage si la base est vide.
 *
 * Repond au besoin "Donnees de test : jeu de donnees fictif genere au demarrage
 * pour peupler la demo". Desactive en production via le profil prod
 * (app.amorce.actif = false), pour ne jamais creer de comptes a mot de passe
 * connu sur le VPS.
 *
 * Volontairement declenche par ApplicationReadyEvent plutot que par un
 * {@link ApplicationRunner} : la base est alors totalement initialisee,
 * index compris.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AmorceDonnees {

    /** Mot de passe commun aux comptes de demonstration. */
    public static final String MOT_DE_PASSE_DEMO = "MotDePasse2026!";
    public static final String EMAIL_ORGANISATEUR = "bde@asso-campus.fr";
    public static final String EMAIL_ACHETEUR = "etudiant@asso-campus.fr";

    private final UtilisateurDepot utilisateurDepot;
    private final EvenementDepot evenementDepot;
    private final PasswordEncoder encodeur;
    private final ProprietesApplication proprietes;

    @EventListener(ApplicationReadyEvent.class)
    public void amorcer() {
        if (proprietes.amorce() == null || !proprietes.amorce().actif()) {
            return;
        }
        if (utilisateurDepot.count() > 0) {
            log.info("Amorce ignoree : la base contient deja des utilisateurs");
            return;
        }

        Utilisateur organisateur = utilisateurDepot.save(Utilisateur.builder()
                .email(EMAIL_ORGANISATEUR)
                .motDePasseHache(encodeur.encode(MOT_DE_PASSE_DEMO))
                .nomComplet("BDE Campus Lille")
                .role(Role.ORGANISATEUR)
                .actif(true)
                .build());

        utilisateurDepot.save(Utilisateur.builder()
                .email(EMAIL_ACHETEUR)
                .motDePasseHache(encodeur.encode(MOT_DE_PASSE_DEMO))
                .nomComplet("Camille Dupont")
                .role(Role.ACHETEUR)
                .actif(true)
                .build());

        Instant maintenant = Instant.now();

        List<Evenement> evenements = List.of(
                evenement("Soiree de rentree 2027", """
                                La soiree d'ouverture de l'annee : DJ set, bar a tarif etudiant
                                et photobooth. Entree reservee aux etudiants du campus.""",
                        maintenant.plus(21, ChronoUnit.DAYS), "Le Hangar, Lille",
                        1200, 250, StatutEvenement.OUVERT, organisateur.getId()),

                evenement("Gala annuel", """
                                Diner assis, remise des diplomes et soiree dansante.
                                Tenue correcte exigee.""",
                        maintenant.plus(60, ChronoUnit.DAYS), "Hotel de Ville, Lille",
                        4500, 180, StatutEvenement.OUVERT, organisateur.getId()),

                // Volontairement presque complet : sert a demontrer en soutenance
                // le comportement du stock sous achats simultanes.
                evenementPresqueComplet("Tournoi e-sport inter-campus", """
                                Tournoi en equipes de cinq, lots offerts par les partenaires.
                                Inscription a la place, pas a l'equipe.""",
                        maintenant.plus(10, ChronoUnit.DAYS), "Ynov Campus Lille",
                        500, 100, 3, organisateur.getId()),

                evenement("Conference cybersecurite", """
                                Retour d'experience d'un analyste SOC sur la gestion d'incident.
                                Ouvert aux exterieurs.""",
                        maintenant.plus(35, ChronoUnit.DAYS), "Amphi A, Ynov Campus Lille",
                        0, 120, StatutEvenement.BROUILLON, organisateur.getId()));

        evenementDepot.saveAll(evenements);

        log.info("""

                ==================== JEU DE DONNEES DE DEMONSTRATION ====================
                  Organisateur : {} / {}
                  Acheteur     : {} / {}
                  {} evenements crees (dont un presque complet pour tester la concurrence)
                  Documentation interactive : http://localhost:8080/swagger-ui.html
                ========================================================================
                """,
                EMAIL_ORGANISATEUR, MOT_DE_PASSE_DEMO,
                EMAIL_ACHETEUR, MOT_DE_PASSE_DEMO,
                evenements.size());
    }

    private Evenement evenement(String nom, String description, Instant date, String lieu,
                                long prixCentimes, int places, StatutEvenement statut,
                                String organisateurId) {
        return Evenement.builder()
                .nom(nom).description(description).dateDebut(date).lieu(lieu)
                .prixCentimes(prixCentimes)
                .placesTotal(places).placesRestantes(places)
                .statut(statut).organisateurId(organisateurId).version(0L)
                .build();
    }

    private Evenement evenementPresqueComplet(String nom, String description, Instant date, String lieu,
                                              long prixCentimes, int places, int restantes,
                                              String organisateurId) {
        Evenement evenement = evenement(nom, description, date, lieu, prixCentimes, places,
                StatutEvenement.OUVERT, organisateurId);
        evenement.setPlacesRestantes(restantes);
        return evenement;
    }
}
