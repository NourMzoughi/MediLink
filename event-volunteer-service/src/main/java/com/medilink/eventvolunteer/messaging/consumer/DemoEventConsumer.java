package com.medilink.eventvolunteer.messaging.consumer;

import com.medilink.eventvolunteer.config.RabbitConfig;
import com.medilink.eventvolunteer.messaging.event.DomainEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("messaging-demo")
public class DemoEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(DemoEventConsumer.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public DemoEventConsumer(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @RabbitListener(queues = RabbitConfig.DEMO_QUEUE)
    public void receive(Message message) {
        DomainEvent event = json.readValue(message.getBody(), DomainEvent.class);
        if (event == null || event.eventId() == null || event.eventType() == null
                || event.occurredAt() == null || event.healthEventId() == null || event.schemaVersion() != 1) {
            throw new IllegalArgumentException("Enveloppe événement invalide");
        }

        int inserted = jdbc.update("INSERT INTO event_demo_inbox (id) VALUES (?) ON CONFLICT DO NOTHING",
                event.eventId());
        if (inserted == 1) {
            LOG.info("RabbitMQ événement reçu {} {}", event.eventId(), event.eventType());
        } else {
            LOG.info("RabbitMQ doublon ignoré {}", event.eventId());
        }
    }
}
