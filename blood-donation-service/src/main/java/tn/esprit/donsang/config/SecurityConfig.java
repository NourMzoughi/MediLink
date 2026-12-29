package tn.esprit.donsang.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Sécurité Keycloak (resource server JWT), même validation que Gateway / Event :
 * signature, dates, issuer du realm medilink et audience medilink-api.
 * Les rôles métier sont lus dans realm_access.roles.
 *
 * Droits :
 * - GET /api/campagnes/**                      : tous les rôles (consultation des campagnes)
 * - GET /api/dons, /api/dons/**                : ADMIN, DOCTOR (dons, éligibilité, statistiques)
 * - tout le reste de /api/**                   : ADMIN (création, modification, suppression)
 * - Swagger et /actuator/health                : public
 *
 * blood-donation.security.enabled=false (SECURITY_ENABLED=false) désactive la sécurité
 * pour lancer le service seul, sans Keycloak.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final List<String> ROLES = List.of("ADMIN", "PATIENT", "DOCTOR", "VOLUNTEER");
    private static final String[] PUBLIC = {"/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**"};

    @Value("${blood-donation.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    JwtDecoder jwtDecoder(@Value("${medilink.security.issuer:http://localhost:8180/realms/medilink}") String issuer,
                          @Value("${medilink.security.audience:medilink-api}") String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(issuer + "/protocol/openid-connect/certs").build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                jwt -> jwt.getAudience() != null && jwt.getAudience().contains(audience) && jwt.getExpiresAt() != null
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Audience ou expiration invalide", null))));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopes = new JwtGrantedAuthoritiesConverter();
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>(scopes.convert(jwt));
            var realm = jwt.getClaimAsMap("realm_access");
            if (realm != null && realm.get("roles") instanceof Collection<?> roles) {
                for (String role : ROLES) {
                    if (roles.contains(role)) authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
            return authorities;
        });
        return converter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (!securityEnabled) {
            return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
        }

        return http
            .authorizeHttpRequests(a -> a
                .requestMatchers(PUBLIC).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/campagnes", "/api/campagnes/**").hasAnyRole("ADMIN", "PATIENT", "DOCTOR", "VOLUNTEER")
                .requestMatchers(HttpMethod.GET, "/api/dons", "/api/dons/**").hasAnyRole("ADMIN", "DOCTOR")
                .requestMatchers("/api/**").hasRole("ADMIN")
                .anyRequest().denyAll())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> erreur(res, 401))
                .accessDeniedHandler((req, res, ex) -> erreur(res, 403)))
            .oauth2ResourceServer(o -> o
                .jwt(j -> j.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint((req, res, ex) -> erreur(res, 401)))
            .build();
    }

    private void erreur(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        response.setContentType("application/json;charset=UTF-8");
        String message = status == 401 ? "Authentification requise : jeton Keycloak absent ou invalide"
                                       : "Accès interdit : rôle insuffisant";
        response.getWriter().write("{\"status\":" + status + ",\"code\":\"" + (status == 401 ? "UNAUTHORIZED" : "FORBIDDEN")
                + "\",\"message\":\"" + message + "\"}");
    }
}
