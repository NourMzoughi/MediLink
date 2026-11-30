package com.medilink.forum.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Vue minimale d'un utilisateur renvoyée par user-service (étape 8, OpenFeign). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(
        Long id,
        String firstName,
        String lastName,
        String email,
        String role
) {
}
