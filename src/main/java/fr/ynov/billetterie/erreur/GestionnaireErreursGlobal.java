package fr.ynov.billetterie.erreur;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

/**
 * Traduit toutes les exceptions en reponses JSON normalisees (RFC 7807 ProblemDetail).
 * Objectif : le client recoit toujours la meme forme d'erreur, avec un code exploitable.
 */
@RestControllerAdvice
@Slf4j
public class GestionnaireErreursGlobal {

    private static final String BASE_TYPE = "https://billetterie.ynov.fr/erreurs/";

    @ExceptionHandler(ExceptionMetier.class)
    public ProblemDetail traiterMetier(ExceptionMetier ex) {
        ProblemDetail probleme = construire(ex.getCode().statut(), ex.getCode().name(), ex.getMessage());
        ex.getDetails().forEach(probleme::setProperty);
        log.info("Erreur metier {} : {}", ex.getCode(), ex.getMessage());
        return probleme;
    }

    /** Violations de @Valid sur les corps de requete : on renvoie le detail champ par champ. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail traiterValidation(MethodArgumentNotValidException ex) {
        Map<String, String> champs = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> champs.putIfAbsent(e.getField(), e.getDefaultMessage()));
        ex.getBindingResult().getGlobalErrors()
                .forEach(e -> champs.putIfAbsent(e.getObjectName(), e.getDefaultMessage()));

        ProblemDetail probleme = construire(CodeErreur.DONNEES_INVALIDES.statut(),
                CodeErreur.DONNEES_INVALIDES.name(), CodeErreur.DONNEES_INVALIDES.libelle());
        probleme.setProperty("champs", champs);
        return probleme;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail traiterContraintes(ConstraintViolationException ex) {
        Map<String, String> champs = new LinkedHashMap<>();
        ex.getConstraintViolations()
                .forEach(v -> champs.putIfAbsent(v.getPropertyPath().toString(), v.getMessage()));

        ProblemDetail probleme = construire(CodeErreur.DONNEES_INVALIDES.statut(),
                CodeErreur.DONNEES_INVALIDES.name(), CodeErreur.DONNEES_INVALIDES.libelle());
        probleme.setProperty("champs", champs);
        return probleme;
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
    public ProblemDetail traiterCorpsIllisible(Exception ex) {
        return construire(CodeErreur.DONNEES_INVALIDES.statut(), CodeErreur.DONNEES_INVALIDES.name(),
                "Le corps de la requete est illisible ou un parametre est du mauvais type");
    }

    /**
     * Index unique viole (ex. deux billets avec le meme code de validation).
     * C'est le filet de securite cote base quand la verification applicative a ete contournee.
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ProblemDetail traiterDoublon(DuplicateKeyException ex) {
        log.warn("Violation d'index unique", ex);
        return construire(HttpStatus.CONFLICT, "DOUBLON", "Cette ressource existe deja");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail traiterAccesRefuse(AccessDeniedException ex) {
        return construire(CodeErreur.ACCES_REFUSE.statut(), CodeErreur.ACCES_REFUSE.name(),
                CodeErreur.ACCES_REFUSE.libelle());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail traiterAuthentification(AuthenticationException ex) {
        return construire(CodeErreur.IDENTIFIANTS_INVALIDES.statut(),
                CodeErreur.IDENTIFIANTS_INVALIDES.name(), CodeErreur.IDENTIFIANTS_INVALIDES.libelle());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail traiterRouteInconnue(NoResourceFoundException ex) {
        return construire(HttpStatus.NOT_FOUND, "ROUTE_INTROUVABLE", "Cette route n'existe pas");
    }

    /** Dernier filet : on journalise la trace complete mais on n'expose rien au client. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail traiterInattendue(Exception ex) {
        log.error("Erreur inattendue", ex);
        return construire(CodeErreur.ERREUR_INTERNE.statut(), CodeErreur.ERREUR_INTERNE.name(),
                CodeErreur.ERREUR_INTERNE.libelle());
    }

    private ProblemDetail construire(HttpStatus statut, String code, String message) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, message);
        probleme.setTitle(statut.getReasonPhrase());
        probleme.setType(URI.create(BASE_TYPE + code.toLowerCase()));
        probleme.setProperty("code", code);
        probleme.setProperty("horodatage", Instant.now().toString());
        return probleme;
    }
}
