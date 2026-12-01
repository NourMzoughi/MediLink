package com.medilink.eventvolunteer.messaging.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DomainEvent(
        UUID eventId,
        DomainEventType eventType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant occurredAt,
        int schemaVersion,
        Long healthEventId,
        Long registrationId,
        Long missionId,
        Long applicationId,
        Long userId) {
}
