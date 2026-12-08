package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Représentation de la ressource · missions")
public record VolunteerMissionResponse(

        @Schema(example = "42")
        Long id,
        @Schema(example = "42")
        Long eventId,
        String title,
        String description,
        @Schema(example = "42")
        Integer requiredVolunteers,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime startTime,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime endTime

) {
}
