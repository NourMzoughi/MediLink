package com.medilink.userservice.event;

import java.util.UUID;

/**
 * Transforme un événement métier interne de user-service en contrat d'intégration RabbitMQ v1.
 */
public final class UserIntegrationMapper {

    private UserIntegrationMapper() {
    }

    public static UserIntegrationEvent toIntegrationEvent(UserDomainEvent event) {
        return new UserIntegrationEvent(
                UUID.randomUUID(),
                event.eventType(),
                event.occurredAt(),
                UserIntegrationEvent.SCHEMA_VERSION,
                UserIntegrationEvent.SOURCE,
                event.userId(),
                event.role(),
                event.status(),
                event.previousStatus()
        );
    }
}
