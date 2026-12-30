package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "Données de création ou de modification · candidatures")
public record VolunteerApplicationRequest(

        @NotNull(message = "La mission est obligatoire")
        @Positive(message = "Identifiant mission invalide")
        @Schema(example = "42")
        Long missionId,

        @NotNull(message = "L'utilisateur est obligatoire")
        @Positive(message = "Identifiant utilisateur invalide")
        @Schema(example = "42")
        Long userId

) {
}
