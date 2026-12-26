package com.medilink.userservice.config;

import com.medilink.userservice.security.KeycloakJwtAuthenticationConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.http.HttpMethod;
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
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

    @Bean
    SecurityFilterChain security(HttpSecurity http,
            @Value("${medilink.directory.key:}") String directoryKey) throws Exception {

        return http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/internal/directory/*").access((authentication, context) -> {
                    String supplied = context.getRequest().getHeader("X-Directory-Key");
                    return new org.springframework.security.authorization.AuthorizationDecision(
                        !directoryKey.isBlank() && directoryKey.equals(supplied));
                })
                .anyRequest().hasAnyRole("ADMIN","PATIENT","DOCTOR","VOLUNTEER"))
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> error(res,401)).accessDeniedHandler((req,res,ex) -> error(res,403)))
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(new KeycloakJwtAuthenticationConverter())).authenticationEntryPoint((req,res,ex) -> error(res,401)))
            .build();
    }
    private void error(jakarta.servlet.http.HttpServletResponse response, int status) throws java.io.IOException {
        response.setStatus(status);
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"code\":\"" + (status == 401 ? "UNAUTHORIZED" : "FORBIDDEN") + "\"}");
    }
}
