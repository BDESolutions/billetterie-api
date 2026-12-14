package fr.ynov.billetterie.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import fr.ynov.billetterie.domaine.Role;
import fr.ynov.billetterie.securite.FiltreAuthentificationJwt;
import fr.ynov.billetterie.securite.GestionnaireAccesRefuse;
import fr.ynov.billetterie.securite.PointEntreeNonAutorise;
import lombok.RequiredArgsConstructor;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class ConfigurationSecurite {

    private final FiltreAuthentificationJwt filtreJwt;
    private final PointEntreeNonAutorise pointEntree;
    private final GestionnaireAccesRefuse gestionnaireAccesRefuse;
    private final ProprietesApplication proprietes;

    @Bean
    public SecurityFilterChain chaineFiltres(HttpSecurity http) throws Exception {
        http
                // API stateless consommee par un front separe : pas de session, pas de CSRF cookie.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(pointEntree)
                        .accessDeniedHandler(gestionnaireAccesRefuse))
                .authorizeHttpRequests(routes -> routes
                        // --- Public ---
                        .requestMatchers(HttpMethod.POST, "/api/auth/inscription", "/api/auth/connexion")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/evenements", "/api/evenements/*").permitAll()
                        // Le webhook est authentifie par la signature Stripe, pas par un JWT.
                        .requestMatchers(HttpMethod.POST, "/api/paiements/webhook").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                        // --- Organisateur uniquement ---
                        .requestMatchers("/api/organisateur/**").hasRole(Role.ORGANISATEUR.name())
                        .requestMatchers("/api/scan/**").hasRole(Role.ORGANISATEUR.name())
                        .requestMatchers(HttpMethod.POST, "/api/evenements").hasRole(Role.ORGANISATEUR.name())
                        .requestMatchers(HttpMethod.PUT, "/api/evenements/*", "/api/evenements/*/**")
                        .hasRole(Role.ORGANISATEUR.name())
                        .requestMatchers(HttpMethod.DELETE, "/api/evenements/*").hasRole(Role.ORGANISATEUR.name())

                        // --- Tout le reste exige un compte ---
                        .anyRequest().authenticated())
                .addFilterBefore(filtreJwt, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** BCrypt avec un cout de 12 : plus lent qu'un hachage simple, c'est le but. */
    @Bean
    public PasswordEncoder encodeurMotDePasse() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(proprietes.originesAutorisees());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
