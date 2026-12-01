package com.medilink.eventvolunteer.messaging.producer;

import com.medilink.eventvolunteer.entity.EventRegistration;
import com.medilink.eventvolunteer.entity.HealthEvent;
import com.medilink.eventvolunteer.entity.VolunteerApplication;
import com.medilink.eventvolunteer.messaging.event.DomainEvent;
import com.medilink.eventvolunteer.messaging.event.DomainEventType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class EventOutbox {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public EventOutbox(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void enqueue(DomainEventType type, HealthEvent event) {
        persist(new DomainEvent(UUID.randomUUID(), type, Instant.now(), 1,
                event.getId(), null, null, null, null,
                type == DomainEventType.HealthEventPublished ? new DomainEvent.PublishedHealthEvent(
                        event.getType().name(), event.getTitle(), event.getDescription(), event.getCity(),
                        event.getLocation(), event.getStartDate(), event.getEndDate(), event.getCapacity(),
                        event.getOrganizerId()) : null));
    }

    public void enqueue(DomainEventType type, EventRegistration registration) {
        persist(new DomainEvent(UUID.randomUUID(), type, Instant.now(), 1,
                registration.getEvent().getId(), registration.getId(), null, null, registration.getUserId(), null));
    }

    public void enqueue(DomainEventType type, VolunteerApplication application) {
        persist(new DomainEvent(UUID.randomUUID(), type, Instant.now(), 1,
                application.getMission().getEvent().getId(), null, application.getMission().getId(),
                application.getId(), application.getUserId(), null));
    }

    private void persist(DomainEvent event) {
        jdbc.update("INSERT INTO event_outbox (id, routing_key, payload) VALUES (?, ?, ?)",
                event.eventId(), event.eventType().routingKey(), json.writeValueAsString(event));
    }
}
