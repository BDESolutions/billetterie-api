package fr.ynov.billetterie.erreur;

import java.util.HashMap;
import java.util.Map;

import lombok.Getter;

/**
 * Exception applicative portant un code du catalogue.
 * Le gestionnaire global la traduit en reponse HTTP normalisee.
 */
@Getter
public class ExceptionMetier extends RuntimeException {

    private final CodeErreur code;
    private final transient Map<String, Object> details = new HashMap<>();

    public ExceptionMetier(CodeErreur code) {
        super(code.libelle());
        this.code = code;
    }

    public ExceptionMetier(CodeErreur code, String message) {
        super(message);
        this.code = code;
    }

    /** Ajoute un element de contexte renvoye au client (ex. placesRestantes). */
    public ExceptionMetier avec(String cle, Object valeur) {
        this.details.put(cle, valeur);
        return this;
    }
}
