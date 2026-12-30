package tn.esprit.donsang.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record HealthEventPublishedMessage(UUID eventId, String eventType, Instant occurredAt,
        int schemaVersion, Long healthEventId, Snapshot healthEvent) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Snapshot(String type, String title, String description, String city, String location,
            LocalDateTime startDate, LocalDateTime endDate) {}
}
