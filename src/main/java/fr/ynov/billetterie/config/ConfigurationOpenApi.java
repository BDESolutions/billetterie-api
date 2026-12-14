package fr.ynov.billetterie.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Documentation interactive disponible sur /swagger-ui.html.
 * Le bouton "Authorize" accepte directement le jeton renvoye par /api/auth/connexion.
 */
@Configuration
public class ConfigurationOpenApi {

    private static final String SCHEMA_JWT = "bearerAuth";

    @Bean
    public OpenAPI apiBilletterie() {
        return new OpenAPI()
                .info(new Info()
                        .title("API Billetterie evenementielle")
                        .version("1.0.0")
                        .description("""
                                Billetterie en ligne pour associations etudiantes.
                                Roles : ORGANISATEUR (gestion, scan) et ACHETEUR (achat).
                                """))
                .addSecurityItem(new SecurityRequirement().addList(SCHEMA_JWT))
                .components(new Components().addSecuritySchemes(SCHEMA_JWT,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
