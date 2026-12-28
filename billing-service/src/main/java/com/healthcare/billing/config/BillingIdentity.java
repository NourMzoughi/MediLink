package com.healthcare.billing.config;
import com.healthcare.billing.client.UserClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;
@Component
public class BillingIdentity {
    public record Profile(long id, String role) {}
    private final UserClient users;
    public BillingIdentity(UserClient users) { this.users=users; }
    public Profile resolve(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)) throw forbidden();
        try {
            Map<String,Object> profile=users.me("Bearer "+jwt.getToken().getTokenValue());
            String role=String.valueOf(profile.get("role"));
            if (!(profile.get("id") instanceof Number id) || !jwt.getToken().getSubject().equals(profile.get("keycloakId"))
                || !"ACTIVE".equals(profile.get("status"))
                || !(role.equals("ADMIN") || role.equals("PATIENT"))
                || jwt.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("ROLE_"+role))) throw forbidden();
            return new Profile(id.longValue(),role);
        } catch (RuntimeException ex) { throw forbidden(); }
    }
    public Profile current() { return resolve(SecurityContextHolder.getContext().getAuthentication()); }
    public boolean allowed(Authentication authentication, boolean readInvoice) {
        try { Profile p=resolve(authentication); return p.role().equals("ADMIN") || readInvoice && p.role().equals("PATIENT"); }
        catch (RuntimeException ex) { return false; }
    }
    public static ResponseStatusException forbidden() { return new ResponseStatusException(HttpStatus.FORBIDDEN,"Accès interdit"); }
}
