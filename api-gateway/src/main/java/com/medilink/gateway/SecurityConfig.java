package com.medilink.gateway;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.http.*;
import reactor.core.publisher.Mono;
@Configuration
@EnableWebFluxSecurity

public class SecurityConfig {
    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${medilink.security.issuer:http://localhost:8180/realms/medilink}") String issuer) {
        var decoder = NimbusReactiveJwtDecoder.withJwkSetUri(issuer + "/protocol/openid-connect/certs").build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
            jwt -> jwt.getAudience().contains("medilink-api") && jwt.getExpiresAt() != null
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtConverter() {
        var converter = new JwtAuthenticationConverter();
        var scopes = new JwtGrantedAuthoritiesConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            var authorities = new ArrayList<>(scopes.convert(jwt));
            var realm = jwt.getClaimAsMap("realm_access");
            if (realm != null && realm.get("roles") instanceof Collection<?> roles) {
                for (String role : List.of("ADMIN", "PATIENT", "DOCTOR", "VOLUNTEER", "MODERATOR")) {
                    if (roles.contains(role)) authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
            return authorities;
        });
        return converter;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, JwtAuthenticationConverter converter) {
        var cors = new org.springframework.web.cors.CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:4200"));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-User-Id"));
        cors.setExposedHeaders(List.of("Content-Disposition"));
        var source = new org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return http.cors(c -> c.configurationSource(source)).csrf(ServerHttpSecurity.CsrfSpec::disable)
            .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
            .authorizeExchange(a -> a
                .pathMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                .pathMatchers("/actuator/health").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/users/{id:[0-9]+}", "/api/doctors/**",
                        "/api/patients/user/*", "/api/volunteers/user/*").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/patients", "/api/patients/*").hasAnyRole("ADMIN","DOCTOR")
                .pathMatchers("/api/forum/moderation/**").hasAnyRole("ADMIN","MODERATOR")
                .pathMatchers(HttpMethod.GET, "/api/forum/ai/status").hasAnyRole("ADMIN","MODERATOR","DOCTOR")
                .pathMatchers(HttpMethod.POST, "/api/forum/posts", "/api/forum/ai/draft").hasAnyRole("ADMIN","MODERATOR","DOCTOR")
                .pathMatchers(HttpMethod.GET, "/api/forum/**").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers("/api/forum/categories/**").hasAnyRole("ADMIN","MODERATOR")
                .pathMatchers("/api/forum/posts/**", "/api/forum/comments/**").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/users/me").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/events/**").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers("/api/missions/preferences", "/api/missions/recommendations", "/api/missions/recommendations/**").hasRole("VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/missions/**").hasAnyRole("ADMIN","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/registrations/**").hasAnyRole("ADMIN","PATIENT","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/applications/**").hasAnyRole("ADMIN","VOLUNTEER")
                .pathMatchers(HttpMethod.POST, "/api/registrations").hasAnyRole("ADMIN","PATIENT","VOLUNTEER")
                .pathMatchers(HttpMethod.POST, "/api/applications").hasAnyRole("ADMIN","VOLUNTEER")
                .pathMatchers(HttpMethod.PATCH, "/api/registrations/*/cancel").hasAnyRole("ADMIN","PATIENT","VOLUNTEER")
                .pathMatchers(HttpMethod.PATCH, "/api/applications/*/cancel").hasAnyRole("ADMIN","VOLUNTEER")
                .pathMatchers(HttpMethod.GET, "/api/invoices/**").hasAnyRole("ADMIN","PATIENT")
                .pathMatchers(HttpMethod.GET, "/api/campagnes/*/dons", "/api/dons", "/api/dons/**").hasAnyRole("ADMIN","DOCTOR")
                .pathMatchers(HttpMethod.GET, "/api/campagnes", "/api/campagnes/**").hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER")
                .pathMatchers("/api/**").hasRole("ADMIN")
                .anyExchange().denyAll())
            .exceptionHandling(e -> e.authenticationEntryPoint((exchange, ex) -> error(exchange, 401))
                .accessDeniedHandler((exchange, ex) -> error(exchange, 403)))
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(converter)))
                .authenticationEntryPoint((exchange, ex) -> error(exchange, 401)))
            .build();
    }
    private Mono<Void> error(org.springframework.web.server.ServerWebExchange exchange, int status) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatusCode.valueOf(status));
        if (status == 401) response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(
            ("{\"status\":" + status + ",\"code\":\"" + (status == 401 ? "UNAUTHORIZED" : "FORBIDDEN") + "\"}").getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
}
