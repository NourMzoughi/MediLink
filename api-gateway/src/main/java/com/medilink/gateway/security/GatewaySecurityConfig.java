package com.medilink.gateway.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Étape 11 : la Gateway vérifie les jetons JWT Keycloak avant de router vers le forum
 * (le jeton est ensuite transmis tel quel au forum, qui le vérifie à son tour).
 * <ul>
 *   <li>lecture du forum (GET /api/forum/**) et actuator : publics ;</li>
 *   <li>modération et catégories en écriture : rôles MODERATOR ou ADMIN ;</li>
 *   <li>autres écritures sur /api/forum/** : jeton valide ;</li>
 *   <li>routes des autres microservices : inchangées (ouvertes), chaque équipe les protégera.</li>
 * </ul>
 * medilink.security.enabled=false (défaut) : rien n'est bloqué, comme avant.
 */
@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    private static final String[] STAFF = {"MODERATOR", "ADMIN"};
    /** Créer une discussion : médecins et modérateurs ; les patients commentent. */
    private static final String[] AUTHORS = {"DOCTOR", "MODERATOR", "ADMIN"};

    @Bean
    public SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http,
                                                  @Value("${medilink.security.enabled:false}") boolean enabled) {
        // CORS : géré avant la sécurité par FrontCorsFilter (com.medilink.gateway.cors)
        http.cors(ServerHttpSecurity.CorsSpec::disable)
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
            .formLogin(ServerHttpSecurity.FormLoginSpec::disable);

        if (!enabled) {
            return http.authorizeExchange(ex -> ex.anyExchange().permitAll()).build();
        }

        return http
            .authorizeExchange(ex -> ex
                // requêtes CORS préliminaires du front Angular
                .pathMatchers(HttpMethod.OPTIONS).permitAll()
                .pathMatchers("/actuator/**").permitAll()
                .pathMatchers("/api/forum/moderation/**").hasAnyRole(STAFF)
                .pathMatchers(HttpMethod.POST, "/api/forum/categories", "/api/forum/categories/**").hasAnyRole(STAFF)
                .pathMatchers(HttpMethod.PUT, "/api/forum/categories/**").hasAnyRole(STAFF)
                .pathMatchers(HttpMethod.DELETE, "/api/forum/categories/**").hasAnyRole(STAFF)
                .pathMatchers("/api/forum/notifications", "/api/forum/notifications/**").authenticated()
                .pathMatchers(HttpMethod.POST, "/api/forum/posts").hasAnyRole(AUTHORS)
                .pathMatchers(HttpMethod.GET, "/api/forum/**").permitAll()
                .pathMatchers("/api/forum/**").authenticated()
                .anyExchange().permitAll())
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakConverter())))
            .build();
    }

    static ReactiveJwtAuthenticationConverterAdapter keycloakConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new RealmRoles());
        converter.setPrincipalClaimName("preferred_username");
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }

    /** realm_access.roles (Keycloak) → ROLE_xxx. */
    static class RealmRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
        @Override
        public Collection<GrantedAuthority> convert(Jwt jwt) {
            Object realmAccess = jwt.getClaims().get("realm_access");
            if (!(realmAccess instanceof Map<?, ?> map) || !(map.get("roles") instanceof Collection<?> roles)) {
                return List.of();
            }
            return roles.stream()
                    .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + String.valueOf(r).toUpperCase()))
                    .toList();
        }
    }
}
