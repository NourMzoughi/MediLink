package tn.esprit.medilink.medicalrecord.config;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tn.esprit.medilink.medicalrecord.client.IdentityClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MedicalAccessTest {
    private final IdentityClient client = mock(IdentityClient.class);
    private final MedicalAccess access = new MedicalAccess(client);

    private JwtAuthenticationToken identity(String role) {
        Jwt jwt = Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("subject").build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    @Test void onlyActiveLinkedAdministratorCanAccess() {
        when(client.current("Bearer synthetic")).thenReturn(Map.of("keycloakId", "subject", "role", "ADMIN", "status", "ACTIVE"));
        assertTrue(access.allowed(identity("ADMIN")));
        for (String role : List.of("PATIENT", "DOCTOR", "VOLUNTEER", "MODERATOR")) assertFalse(access.allowed(identity(role)));
        assertFalse(access.allowed(null));
        when(client.current("Bearer synthetic")).thenReturn(Map.of("keycloakId", "subject", "role", "ADMIN", "status", "INACTIVE"));
        assertFalse(access.allowed(identity("ADMIN")));
        when(client.current("Bearer synthetic")).thenReturn(Map.of("keycloakId", "different", "role", "ADMIN", "status", "ACTIVE"));
        assertFalse(access.allowed(identity("ADMIN")));
        when(client.current("Bearer synthetic")).thenThrow(new IllegalStateException());
        assertFalse(access.allowed(identity("ADMIN")));
    }
}
