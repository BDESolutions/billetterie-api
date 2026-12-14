package fr.ynov.billetterie.securite;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Renvoie un 401 au format ProblemDetail plutot que la page de connexion par defaut.
 */
@Component
public class PointEntreeNonAutorise implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest requete, HttpServletResponse reponse,
                         AuthenticationException exception) throws IOException {

        reponse.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        reponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        reponse.setCharacterEncoding("UTF-8");
        reponse.getWriter().write("""
                {"type":"https://billetterie.ynov.fr/erreurs/jeton_invalide",\
                "title":"Unauthorized","status":401,\
                "detail":"Authentification requise",\
                "code":"JETON_INVALIDE"}""");
    }
}
