package fr.ynov.billetterie.securite;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Renvoie un 403 au format ProblemDetail.
 */
@Component
public class GestionnaireAccesRefuse implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest requete, HttpServletResponse reponse,
                       AccessDeniedException exception) throws IOException {

        reponse.setStatus(HttpServletResponse.SC_FORBIDDEN);
        reponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        reponse.setCharacterEncoding("UTF-8");
        reponse.getWriter().write("""
                {"type":"https://billetterie.ynov.fr/erreurs/acces_refuse",\
                "title":"Forbidden","status":403,\
                "detail":"Vous n'avez pas les droits sur cette ressource",\
                "code":"ACCES_REFUSE"}""");
    }
}
