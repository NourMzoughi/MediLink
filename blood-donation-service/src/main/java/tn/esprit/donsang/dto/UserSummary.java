package tn.esprit.donsang.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vue minimale d'un utilisateur renvoyée par user-service (GET /api/users/{id}).
 * status : ACTIVE, INACTIVE ou SUSPENDED.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(
        Long id,
        String firstName,
        String lastName,
        String email,
        String role,
        String status
) {
    public boolean estActif() {
        return "ACTIVE".equalsIgnoreCase(status);
    }
}
