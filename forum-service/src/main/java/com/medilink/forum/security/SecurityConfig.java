package com.medilink.forum.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {


    @Bean
    JwtDecoder jwtDecoder(@Value("${medilink.security.issuer:http://localhost:8180/realms/medilink}") String issuer) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(issuer + "/protocol/openid-connect/certs").build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
            jwt -> jwt.getAudience().contains("medilink-api") && jwt.getExpiresAt() != null
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }

    static final String[] STAFF = {"MODERATOR", "ADMIN"};
    /** Créer une discussion : médecins et modérateurs ; les patients répondent (commentaires). */
    static final String[] AUTHORS = {"DOCTOR", "MODERATOR", "ADMIN"};

    @Bean
    public SecurityFilterChain forumSecurity(HttpSecurity http,
                                             org.springframework.core.env.Environment environment) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (environment.matchesProfiles("test") && !environment.getProperty("forum.security.enabled", Boolean.class, true)) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/forum/moderation/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.POST, "/api/forum/categories", "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.PUT, "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers(HttpMethod.DELETE, "/api/forum/categories/**").hasAnyRole(STAFF)
                .requestMatchers("/api/forum/notifications", "/api/forum/notifications/**").hasAnyRole("ADMIN","PATIENT","VOLUNTEER","DOCTOR","MODERATOR")
                .requestMatchers(HttpMethod.POST, "/api/forum/posts", "/api/forum/ai/draft").hasAnyRole(AUTHORS)
                .requestMatchers("/api/forum/ai/**").hasAnyRole(AUTHORS)
                .anyRequest().hasAnyRole("ADMIN","PATIENT","VOLUNTEER","DOCTOR","MODERATOR"))
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtConverter())));
        return http.build();
    }

    static JwtAuthenticationConverter keycloakJwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());

        return converter;
    }
}
