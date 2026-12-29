package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.medilink.eventvolunteer.enums.ApplicationStatus;

import java.time.LocalDateTime;

@Schema(description = "Représentation de la ressource · candidatures")
public record VolunteerApplicationResponse(

        @Schema(example = "42")
        Long id,
        @Schema(example = "42")
        Long missionId,
        @Schema(example = "42")
        Long userId,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime appliedAt,
        ApplicationStatus status,
        Integer hoursCompleted

) {
}
