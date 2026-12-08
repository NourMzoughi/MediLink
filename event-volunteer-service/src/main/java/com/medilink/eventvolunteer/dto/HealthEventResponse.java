package com.medilink.eventvolunteer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.enums.EventType;

import java.time.LocalDateTime;

@Schema(description = "Représentation de la ressource · événements")
public record HealthEventResponse(

        @Schema(example = "42")
        Long id,
        String title,
        String description,
        EventType type,
        String city,
        String location,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime startDate,
        @Schema(description = "Date et heure locales au format ISO 8601")
        LocalDateTime endDate,
        @Schema(example = "42")
        Integer capacity,
        EventStatus status,
        @Schema(example = "42")
        Long organizerId

) {
}
