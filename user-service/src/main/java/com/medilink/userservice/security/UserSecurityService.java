package com.medilink.userservice.security;

import com.medilink.userservice.repository.UserProfileRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Vérifie si l'utilisateur authentifié par Keycloak est propriétaire du profil demandé.
 */
@Component("userSecurity")
public class UserSecurityService {

    private final UserProfileRepository userProfileRepository;

    public UserSecurityService(UserProfileRepository userProfileRepository) {
        this.userProfileRepository = userProfileRepository;
    }

    public boolean isOwner(Long userId, Authentication authentication) {
        if (userId == null || authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        String keycloakId = jwt.getSubject();
        if (keycloakId == null || keycloakId.isBlank()) {
            return false;
        }
        return userProfileRepository.findById(userId)
                .filter(profile -> profile.getStatus().name().equals("ACTIVE"))
                .map(profile -> keycloakId.equals(profile.getKeycloakId()))
                .orElse(false);
    }
}
