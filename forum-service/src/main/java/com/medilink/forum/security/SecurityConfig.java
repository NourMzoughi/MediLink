package com.medilink.forum.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Étape 11 : le forum est un « resource server » OAuth2 qui vérifie lui-même les jetons JWT Keycloak
 * (en plus de la Gateway : un appel direct sur le port 8084 est donc protégé aussi).
 * <ul>
 *   <li>lecture (GET /api/forum/**), Swagger et actuator : publics ;</li>
 *   <li>modération et gestion des catégories : rôles MODERATOR ou ADMIN ;</li>
 *   <li>créer une discussion : DOCTOR, MODERATOR ou ADMIN (les patients commentent et répondent) ;</li>
 *   <li>tout le reste (publier, commenter, signaler, modifier…) : jeton valide obligatoire.</li>
 * </ul>
 * forum.security.enabled=false (défaut, tests, lancement autonome) : tout est ouvert comme avant.
 */
@Configuration
public class SecurityConfig {

    static final String[] STAFF = {"MODERATOR", "ADMIN"};
    /** Créer une discussion : médecins et modérateurs ; les patients répondent (commentaires). */
    static final String[] AUTHORS = {"DOCTOR", "MODERATOR", "ADMIN"};

    @Bean
    public SecurityFilterChain forumSecurity(HttpSecurity http,
                                             @Value("${forum.security.enabled:false}") boolean enabled) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (!enabled) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/forum/moderation/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.POST, "/api/forum/categories", "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.PUT, "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.DELETE, "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers("/api/forum/notifications", "/api/forum/notifications/**").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/forum/posts").hasAnyRole(AUTHORS)
                .requestMatchers(HttpMethod.GET, "/api/forum/**").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtConverter())));
        return http.build();
    }

    static JwtAuthenticationConverter keycloakJwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }
}
