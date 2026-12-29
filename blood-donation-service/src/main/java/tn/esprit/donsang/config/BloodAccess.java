package tn.esprit.donsang.config;

import feign.FeignException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import tn.esprit.donsang.client.UserClient;

import java.util.List;
import java.util.Objects;

@Component
public class BloodAccess {
    private final UserClient users;

    public BloodAccess(UserClient users) {
        this.users = users;
    }

    public AuthorizationManager<RequestAuthorizationContext> roles(String... permitted) {
        return (authentication, context) -> {
            if (!(authentication.get() instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
                return new AuthorizationDecision(false);
            }
            var roles = jwt.getAuthorities().stream().map(a -> a.getAuthority())
                    .filter(a -> List.of("ROLE_ADMIN", "ROLE_PATIENT", "ROLE_DOCTOR", "ROLE_VOLUNTEER").contains(a)).toList();
            if (roles.size() != 1 || !List.of(permitted).contains(roles.get(0).substring(5))) {
                return new AuthorizationDecision(false);
            }
            try {
                var profile = users.me("Bearer " + jwt.getToken().getTokenValue());
                return new AuthorizationDecision(profile != null && profile.id() != null
                        && Objects.equals(profile.keycloakId(), jwt.getToken().getSubject())
                        && "ACTIVE".equals(profile.status()) && roles.get(0).equals("ROLE_" + profile.role()));
            } catch (FeignException ex) {
                return new AuthorizationDecision(false);
            }
        };
    }
}
