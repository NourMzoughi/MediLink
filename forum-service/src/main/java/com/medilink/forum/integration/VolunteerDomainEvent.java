package com.medilink.forum.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/**
 * Enveloppe des messages publiés par event-volunteer-service sur "medilink.events"
 * (clés medilink.event-volunteer.*.*.v1). Seuls les champs utiles au forum sont lus.
 * Exemple (contrat v1, docs/messaging-contract.md) :
 * {"eventId":"…","eventType":"HealthEventPublished","occurredAt":"…","schemaVersion":1,"healthEventId":42,
 *  "healthEvent":{"type":"BLOOD_DONATION","title":"…","city":"Tunis",…,"organizerId":1}}
 * "healthEvent" est une photographie prise à la publication ; absente dans les anciens messages.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VolunteerDomainEvent(
        UUID eventId,
        String eventType,
        String occurredAt,
        int schemaVersion,
        Long healthEventId,
        Long userId,
        HealthEventSummary healthEvent
) {
    public static final String HEALTH_EVENT_PUBLISHED = "HealthEventPublished";
}
