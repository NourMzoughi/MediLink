package tn.esprit.medilink.medicalrecord.config;

import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import tn.esprit.medilink.medicalrecord.client.IdentityClient;

@Component
public class MedicalAccess {
    private final IdentityClient identities;

    public MedicalAccess(IdentityClient identities) {
        this.identities = identities;
    }

    public boolean allowed(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)
                || jwt.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            return false;
        }
        try {
            Map<String, Object> profile = identities.current("Bearer " + jwt.getToken().getTokenValue());
            return profile != null && jwt.getToken().getSubject() != null
                    && jwt.getToken().getSubject().equals(profile.get("keycloakId"))
                    && "ADMIN".equals(profile.get("role")) && "ACTIVE".equals(profile.get("status"));
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
