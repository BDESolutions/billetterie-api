package fr.ynov.billetterie.depot;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import fr.ynov.billetterie.domaine.Utilisateur;

public interface UtilisateurDepot extends MongoRepository<Utilisateur, String> {

    Optional<Utilisateur> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);
}
