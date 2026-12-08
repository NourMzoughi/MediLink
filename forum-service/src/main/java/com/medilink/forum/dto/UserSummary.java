package com.medilink.forum.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vue minimale d'un utilisateur renvoyée par GET /api/users/{id} de user-service (OpenFeign).
 * Contrat réel de user-service : {"id":1,"role":"VOLUNTEER","status":"ACTIVE",...}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(
        Long id,
        Role role,
        Status status
) {
    public enum Role { PATIENT, DOCTOR, VOLUNTEER, ADMIN }

    public enum Status {
        ACTIVE,
        INACTIVE,
        SUSPENDED
    }
}
