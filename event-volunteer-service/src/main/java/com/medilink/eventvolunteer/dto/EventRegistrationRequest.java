package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "Données de création ou de modification · inscriptions")
public record EventRegistrationRequest(

        @NotNull(message = "L'événement est obligatoire")
        @Positive(message = "Identifiant événement invalide")
        @Schema(example = "42")
        Long eventId,

        @NotNull(message = "L'utilisateur est obligatoire")
        @Positive(message = "Identifiant utilisateur invalide")
        @Schema(example = "42")
        Long userId

) {
}
