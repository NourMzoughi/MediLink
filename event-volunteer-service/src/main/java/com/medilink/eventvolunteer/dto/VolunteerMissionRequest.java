
package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

@Schema(description = "Données de création ou de modification · missions")
public record VolunteerMissionRequest(

        @NotNull(message = "L'événement est obligatoire")
        @Positive(message = "Identifiant événement invalide")
        @Schema(example = "42")
        Long eventId,

        @NotBlank(message = "Le titre est obligatoire")
        @Size(max = 150, message = "Maximum 150 caractères")
        String title,

        String description,

        @NotNull(message = "Le nombre de bénévoles est obligatoire")
        @Positive(message = "Le nombre de bénévoles doit être positif")
        @Schema(example = "42")
        Integer requiredVolunteers,

        @NotNull(message = "La date de début est obligatoire")
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime startTime,

        @NotNull(message = "La date de fin est obligatoire")
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime endTime

) {
}
