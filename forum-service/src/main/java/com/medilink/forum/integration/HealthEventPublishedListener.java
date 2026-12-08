package com.medilink.forum.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.service.HealthEventDiscussionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Consommateur asynchrone : reçoit "HealthEventPublished" du service Événement & Volontariat
 * (clé medilink.event-volunteer.health-event.published.v1) et le republie en discussion du forum.
 * <p>
 * Message invalide -> rejeté directement vers la DLQ. Erreur technique -> 2 nouvelles tentatives, puis DLQ.
 */
@Component
@ConditionalOnExpression("${forum.events.enabled:false} and ${forum.integration.health-events.enabled:true}")
public class HealthEventPublishedListener {

    private static final Logger log = LoggerFactory.getLogger(HealthEventPublishedListener.class);

    private final ObjectMapper objectMapper;
    private final HealthEventDiscussionService discussionService;

    public HealthEventPublishedListener(ObjectMapper objectMapper, HealthEventDiscussionService discussionService) {
        this.objectMapper = objectMapper;
        this.discussionService = discussionService;
    }

    @RabbitListener(queues = "${forum.integration.health-events.queue:medilink.forum.health-events.v1}")
    public void onMessage(Message message) {
        VolunteerDomainEvent event = parse(message);
        log.info("RabbitMQ événement reçu {} {} (événement de santé n°{})",
                event.eventId(), event.eventType(), event.healthEventId());
        discussionService.republish(event);
    }

    private VolunteerDomainEvent parse(Message message) {
        VolunteerDomainEvent event;
        try {
            event = objectMapper.readValue(message.getBody(), VolunteerDomainEvent.class);
        } catch (IOException ex) {
            throw new AmqpRejectAndDontRequeueException("JSON illisible : " + ex.getMessage(), ex);
        }
        if (event == null || event.eventId() == null || event.healthEventId() == null || event.healthEventId() <= 0 || event.schemaVersion() != 1
                || !VolunteerDomainEvent.HEALTH_EVENT_PUBLISHED.equals(event.eventType())) {
            throw new AmqpRejectAndDontRequeueException("Enveloppe HealthEventPublished invalide : " + event);
        }
        return event;
    }
}
