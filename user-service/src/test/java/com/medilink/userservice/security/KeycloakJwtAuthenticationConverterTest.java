package com.medilink.userservice.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakJwtAuthenticationConverterTest {

    private final KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter();

    @Test
    void extractsRealmAndResourceRolesWithRolePrefix() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("kc-sub-1")
                .claim("preferred_username", "doctor-demo")
                .claim("realm_access", Map.of("roles", List.of("DOCTOR", "offline_access")))
                .claim("resource_access", Map.of("medilink-client", Map.of("roles", List.of("volunteer"))))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        AbstractAuthenticationToken auth = converter.convert(jwt);

        assertThat(auth.getName()).isEqualTo("doctor-demo");
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_DOCTOR", "ROLE_VOLUNTEER", "ROLE_OFFLINE_ACCESS");
    }
}
