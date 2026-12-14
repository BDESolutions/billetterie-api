package fr.ynov.billetterie.service;

import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.depot.UtilisateurDepot;
import fr.ynov.billetterie.domaine.Utilisateur;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.securite.ServiceJwt;
import fr.ynov.billetterie.web.dto.DemandeConnexion;
import fr.ynov.billetterie.web.dto.DemandeInscription;
import fr.ynov.billetterie.web.dto.ReponseJeton;
import fr.ynov.billetterie.web.dto.ReponseUtilisateur;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceAuthentification {

    private static final String ACTION_INSCRIPTION = "INSCRIPTION";
    private static final String ACTION_CONNEXION = "CONNEXION";

    private final UtilisateurDepot utilisateurDepot;
    private final PasswordEncoder encodeur;
    private final ServiceJwt serviceJwt;
    private final ServiceJournal journal;

    public ReponseJeton inscrire(DemandeInscription demande) {
        String email = demande.email().trim().toLowerCase();

        if (utilisateurDepot.existsByEmailIgnoreCase(email)) {
            journal.enregistrer(ACTION_INSCRIPTION, ServiceJournal.ECHEC, null, null, null,
                    Map.of("email", email, "motif", CodeErreur.EMAIL_DEJA_UTILISE.name()));
            throw new ExceptionMetier(CodeErreur.EMAIL_DEJA_UTILISE);
        }

        Utilisateur utilisateur = utilisateurDepot.save(Utilisateur.builder()
                .email(email)
                .motDePasseHache(encodeur.encode(demande.motDePasse()))
                .nomComplet(demande.nomComplet().trim())
                .role(demande.role())
                .actif(true)
                .build());

        journal.enregistrer(ACTION_INSCRIPTION, ServiceJournal.SUCCES, utilisateur.getId(), null, null,
                Map.of("email", email, "role", demande.role().name()));

        return jetonPour(utilisateur);
    }

    public ReponseJeton connecter(DemandeConnexion demande) {
        String email = demande.email().trim().toLowerCase();

        Utilisateur utilisateur = utilisateurDepot.findByEmailIgnoreCase(email)
                .orElse(null);

        // Meme reponse que le mot de passe soit faux ou le compte inexistant :
        // on evite de reveler quels emails sont inscrits.
        if (utilisateur == null
                || !encodeur.matches(demande.motDePasse(), utilisateur.getMotDePasseHache())) {
            journal.enregistrer(ACTION_CONNEXION, ServiceJournal.ECHEC, null, null, null,
                    Map.of("email", email, "motif", CodeErreur.IDENTIFIANTS_INVALIDES.name()));
            throw new ExceptionMetier(CodeErreur.IDENTIFIANTS_INVALIDES);
        }

        if (!utilisateur.isActif()) {
            journal.enregistrer(ACTION_CONNEXION, ServiceJournal.ECHEC, utilisateur.getId(), null, null,
                    Map.of("email", email, "motif", CodeErreur.COMPTE_DESACTIVE.name()));
            throw new ExceptionMetier(CodeErreur.COMPTE_DESACTIVE);
        }

        journal.enregistrer(ACTION_CONNEXION, ServiceJournal.SUCCES, utilisateur.getId(), null, null,
                Map.of("email", email));

        return jetonPour(utilisateur);
    }

    public Utilisateur parId(String id) {
        return utilisateurDepot.findById(id)
                .orElseThrow(() -> new ExceptionMetier(CodeErreur.JETON_INVALIDE));
    }

    private ReponseJeton jetonPour(Utilisateur utilisateur) {
        return ReponseJeton.de(serviceJwt.genererJeton(utilisateur),
                serviceJwt.dureeValiditeSecondes(),
                ReponseUtilisateur.depuis(utilisateur));
    }
}
