package com.medilink.forum.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vue minimale d'un utilisateur renvoyée par GET /api/users/{id} de user-service (OpenFeign).
 * Contrat réel de user-service : {"id":1,"firstName":"…","role":"PATIENT","status":"ACTIVE"}
 * (status = ACTIVE | INACTIVE | SUSPENDED). Le champ booléen "active" des anciens bouchons
 * de test reste accepté. Champs absents = utilisateur considéré comme actif.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(
        Long id,
        String firstName,
        String lastName,
        String email,
        String role,
        String status,
        Boolean active
) {
    public static final String ACTIVE = "ACTIVE";

    /** false si user-service indique INACTIVE / SUSPENDED (ou active=false). */
    public boolean estActif() {
        if (Boolean.FALSE.equals(active)) {
            return false;
        }
        return status == null || ACTIVE.equalsIgnoreCase(status);
    }
}
