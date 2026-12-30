package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.medilink.eventvolunteer.enums.RegistrationStatus;

import java.time.LocalDateTime;

@Schema(description = "Représentation de la ressource · inscriptions")
public record EventRegistrationResponse(

        @Schema(example = "42")
        Long id,
        @Schema(example = "42")
        Long eventId,
        @Schema(example = "42")
        Long userId,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime registeredAt,
        RegistrationStatus status

) {
}
