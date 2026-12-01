package com.medilink.forum.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vue minimale d'un utilisateur renvoyée par GET /api/users/{id} de user-service (OpenFeign).
 * Contrat commun avec event-volunteer-service : {"id":10,"active":true,...}.
 * active = null est accepté (user-service qui ne gère pas encore ce champ).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(
        Long id,
        String firstName,
        String lastName,
        String email,
        String role,
        Boolean active
) {
}
