package com.medilink.forum.security;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.ExternalServiceException;
import com.medilink.forum.exception.ForbiddenActionException;
import feign.FeignException;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {

    private final boolean enabled;
    private final UserClient userClient;

    public CurrentUser(Environment environment, UserClient userClient) {
        this.enabled = !environment.matchesProfiles("test")
                || environment.getProperty("forum.security.enabled", Boolean.class, true);
        this.userClient = userClient;
    }

    /** Vérifie que l'utilisateur authentifié est bien {@code claimedUserId} (403 sinon). */
    public void assertActsAs(Long claimedUserId) {
        if (!enabled) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken jwtAuth)) {
            throw new ForbiddenActionException("Jeton Keycloak requis");
        }
        Long profileId = profileIdOf(jwtAuth);
        if (!profileId.equals(claimedUserId)) {
            throw new ForbiddenActionException("Votre jeton correspond à l'utilisateur #" + profileId
                    + " : impossible d'agir au nom de #" + claimedUserId);
        }
    }

    /** Modérateur ou administrateur ? (toujours vrai quand la sécurité est désactivée). */
    public boolean isStaff() {
        if (!enabled) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && isStaff(auth);
    }

    private static boolean isStaff(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a ->
                a.getAuthority().equals("ROLE_MODERATOR") || a.getAuthority().equals("ROLE_ADMIN"));
    }

    private Long profileIdOf(JwtAuthenticationToken auth) {
        try {
            UserSummary user = userClient.currentProfile();
            if (user == null || user.id() == null || user.status() != UserSummary.Status.ACTIVE
                    || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_" + user.role()))) {
                throw new ForbiddenActionException("Profil actif requis");
            }
            return user.id();
        } catch (FeignException ex) {
            if (ex.status() == 404 || ex.status() == 403) {
                throw new ForbiddenActionException("Profil inaccessible");
            }
            throw new ExternalServiceException("Service utilisateur indisponible", ex);
        }
    }
}
