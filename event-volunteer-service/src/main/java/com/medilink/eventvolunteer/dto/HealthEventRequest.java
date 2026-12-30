
package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.medilink.eventvolunteer.enums.EventType;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

@Schema(description = "Données de création ou de modification · événements")
public record HealthEventRequest(

        @NotBlank(message = "Le titre est obligatoire")
        @Size(max = 150, message = "Maximum 150 caractères")
        String title,

        String description,

        @NotNull(message = "Le type est obligatoire")
        EventType type,

        @NotBlank(message = "La ville est obligatoire")
        @Size(max = 255)
        String city,

        @Size(max = 255)
        String location,

        @NotNull(message = "La date de début est obligatoire")
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime startDate,

        @NotNull(message = "La date de fin est obligatoire")
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime endDate,

        @NotNull(message = "La capacité est obligatoire")
        @Positive(message = "La capacité doit être positive")
        @Schema(example = "42")
        Integer capacity,

        @NotNull(message = "L'organisateur est obligatoire")
        @Positive(message = "Identifiant organisateur invalide")
        @Schema(example = "42")
        Long organizerId

) {
}
