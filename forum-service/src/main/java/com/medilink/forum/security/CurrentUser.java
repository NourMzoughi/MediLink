package com.medilink.forum.security;

import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import com.medilink.forum.exception.ExternalServiceException;
import com.medilink.forum.exception.ForbiddenActionException;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Relie le jeton Keycloak au profil user-service et empêche d'agir au nom d'un autre utilisateur.
 * <p>
 * L'e-mail du jeton est recherché dans user-service (OpenFeign : GET /api/users/email/{email}) ;
 * l'identifiant obtenu doit être celui envoyé dans la requête (authorId, reporterId ou en-tête X-User-Id).
 * Les rôles MODERATOR et ADMIN peuvent agir pour n'importe qui. Sans sécurité : aucun contrôle.
 */
@Component
public class CurrentUser {

    private final boolean enabled;
    private final UserClient userClient;

    public CurrentUser(@Value("${forum.security.enabled:false}") boolean enabled, UserClient userClient) {
        this.enabled = enabled;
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
        if (isStaff(auth)) {
            return;
        }
        String email = jwtAuth.getToken().getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new ForbiddenActionException("Le jeton Keycloak ne contient pas d'e-mail");
        }
        Long profileId = profileIdOf(email);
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

    private Long profileIdOf(String email) {
        try {
            UserSummary user = userClient.getUserByEmail(email);
            if (user == null || user.id() == null) {
                throw new ForbiddenActionException("Aucun profil user-service pour " + email);
            }
            return user.id();
        } catch (FeignException.NotFound ex) {
            throw new ForbiddenActionException("Aucun profil user-service pour " + email);
        } catch (FeignException ex) {
            throw new ExternalServiceException("user-service indisponible (statut " + ex.status() + ")", ex);
        } catch (ForbiddenActionException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ExternalServiceException("user-service injoignable : " + ex.getMessage(), ex);
        }
    }
}
