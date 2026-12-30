package com.medilink.userservice.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe JSON versionnée publiée par user-service sur l'exchange topic medilink.events.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserIntegrationEvent(
        UUID eventId,
        UserEventType eventType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant occurredAt,
        int schemaVersion,
        String source,
        Long userId,
        UserRole role,
        UserStatus status,
        UserStatus previousStatus
) {
    public static final int SCHEMA_VERSION = 1;
    public static final String SOURCE = "user-service";

    public String routingKey() {
        return eventType.routingKey();
    }
}
