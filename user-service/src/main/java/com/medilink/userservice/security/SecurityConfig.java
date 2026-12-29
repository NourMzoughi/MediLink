package com.medilink.userservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuration de sécurité Keycloak (OAuth2 Resource Server JWT + rôles).
 * Activée lorsque user.security.enabled=true ; désactivée par défaut pour préserver les tests et l'intégration ouverte.
 */
@Configuration
public class SecurityConfig {

    @Configuration
    @EnableMethodSecurity
    @ConditionalOnProperty(prefix = "user.security", name = "enabled", havingValue = "true")
    static class EnabledKeycloakSecurity {

        @Bean
        SecurityFilterChain keycloakSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(
                                    "/swagger-ui/**",
                                    "/swagger-ui.html",
                                    "/v3/api-docs/**",
                                    "/actuator/health",
                                    "/actuator/info"
                            ).permitAll()
                            .anyRequest().authenticated()
                    )
                    .oauth2ResourceServer(oauth2 -> oauth2
                            .jwt(jwt -> jwt.jwtAuthenticationConverter(new KeycloakJwtAuthenticationConverter()))
                    )
                    .build();
        }

        @Bean
        @ConditionalOnMissingBean
        JwtDecoder jwtDecoder(
                @Value("${user.security.jwk-set-uri:http://localhost:8180/realms/medilink/protocol/openid-connect/certs}")
                String jwkSetUri) {
            return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        }
    }

    @Configuration
    @ConditionalOnProperty(prefix = "user.security", name = "enabled", havingValue = "false", matchIfMissing = true)
    static class DisabledSecurity {

        @Bean
        SecurityFilterChain openSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .build();
        }
    }
}
