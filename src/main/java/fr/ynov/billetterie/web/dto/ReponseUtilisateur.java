package fr.ynov.billetterie.web.dto;

import fr.ynov.billetterie.domaine.Role;
import fr.ynov.billetterie.domaine.Utilisateur;

public record ReponseUtilisateur(String id, String email, String nomComplet, Role role) {

    public static ReponseUtilisateur depuis(Utilisateur utilisateur) {
        return new ReponseUtilisateur(utilisateur.getId(), utilisateur.getEmail(),
                utilisateur.getNomComplet(), utilisateur.getRole());
    }
}
