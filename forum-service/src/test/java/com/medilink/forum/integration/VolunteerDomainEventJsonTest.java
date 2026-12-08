package com.medilink.forum.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Lit exactement l'exemple de event-volunteer-service/docs/messaging-contract.md (HealthEventPublished v1). */
class VolunteerDomainEventJsonTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void readsTheSharedContractWithSnapshot() throws Exception {
        String payload = """
                {
                  "eventId": "4e192170-d1c9-4413-b314-c88aefe2b5a7",
                  "eventType": "HealthEventPublished",
                  "occurredAt": "2026-12-01T14:06:05.870550300Z",
                  "schemaVersion": 1,
                  "healthEventId": 6,
                  "healthEvent": {
                    "type": "BLOOD_DONATION",
                    "title": "Collecte fictive c9f40d44",
                    "description": "Collecte universitaire fictive",
                    "city": "Tunis",
                    "location": "Centre fictif",
                    "startDate": "2026-12-09T15:06:05",
                    "endDate": "2026-12-09T18:06:05",
                    "capacity": 24,
                    "organizerId": 1001
                  }
                }
                """;

        VolunteerDomainEvent event = json.readValue(payload, VolunteerDomainEvent.class);

        assertThat(event.eventType()).isEqualTo(VolunteerDomainEvent.HEALTH_EVENT_PUBLISHED);
        assertThat(event.healthEventId()).isEqualTo(6L);
        assertThat(event.healthEvent().type()).isEqualTo(HealthEventSummary.BLOOD_DONATION);
        assertThat(event.healthEvent().organizerId()).isEqualTo(1001L);
        assertThat(event.healthEvent().startDate()).isEqualTo(LocalDateTime.of(2026, 12, 9, 15, 6, 5));
    }

    @Test
    void readsOldMessagesWithoutSnapshot() throws Exception {
        VolunteerDomainEvent event = json.readValue("""
                {"eventId":"11111111-1111-1111-1111-111111111111","eventType":"HealthEventPublished",
                 "occurredAt":"2026-12-01T10:00:00Z","schemaVersion":1,"healthEventId":42,"unknown":"ignoré"}
                """, VolunteerDomainEvent.class);

        assertThat(event.healthEventId()).isEqualTo(42L);
        assertThat(event.healthEvent()).isNull();
    }
}
