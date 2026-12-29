package com.medilink.userservice.event;

/**
 * Types d'événements asynchrones publiés par user-service sur l'exchange medilink.events.
 */
public enum UserEventType {
    USER_CREATED("medilink.user.profile.created.v1"),
    USER_UPDATED("medilink.user.profile.updated.v1"),
    USER_STATUS_CHANGED("medilink.user.status.changed.v1"),
    USER_DELETED("medilink.user.profile.deleted.v1");

    private final String routingKey;

    UserEventType(String routingKey) {
        this.routingKey = routingKey;
    }

    public String routingKey() {
        return routingKey;
    }
}
