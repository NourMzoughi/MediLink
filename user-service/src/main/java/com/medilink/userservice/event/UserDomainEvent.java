package com.medilink.userservice.event;

import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;

import java.time.Instant;

/**
 * Événement interne publié dans la transaction Spring puis relayé vers RabbitMQ après commit.
 */
public record UserDomainEvent(
        UserEventType eventType,
        Long userId,
        UserRole role,
        UserStatus status,
        UserStatus previousStatus,
        Instant occurredAt
) {
}
