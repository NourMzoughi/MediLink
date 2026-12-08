package com.medilink.forum.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

/** Vue d'un événement de santé renvoyée par GET /api/events/{id} de event-volunteer-service. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record HealthEventSummary(
        Long id,
        String title,
        String description,
        String type,
        String city,
        String location,
        LocalDateTime startDate,
        LocalDateTime endDate,
        Integer capacity,
        String status,
        Long organizerId
) {
    public static final String BLOOD_DONATION = "BLOOD_DONATION";
}
