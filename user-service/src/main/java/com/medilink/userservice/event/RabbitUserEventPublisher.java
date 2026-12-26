package com.medilink.userservice.event;

import com.medilink.userservice.config.UserEventsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

/**
 * Publie de façon asynchrone les événements utilisateur sur l'exchange commun RabbitMQ après commit MySQL.
 */
@Component
@ConditionalOnProperty(prefix = "user.events", name = "enabled", havingValue = "true")
public class RabbitUserEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitUserEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final UserEventsProperties properties;

    public RabbitUserEventPublisher(RabbitTemplate rabbitTemplate,
                                    ObjectMapper objectMapper,
                                    UserEventsProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserEvent(UserDomainEvent domainEvent) {
        UserIntegrationEvent payload = UserIntegrationMapper.toIntegrationEvent(domainEvent);
        try {
            String json = objectMapper.writeValueAsString(payload);
            Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setMessageId(payload.eventId().toString())
                    .setAppId(UserIntegrationEvent.SOURCE)
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .build();
            rabbitTemplate.send(properties.getExchange(), payload.routingKey(), message);
            log.info("Événement publié sur RabbitMQ [{}] {} userId={} status={}",
                    payload.routingKey(), payload.eventId(), payload.userId(), payload.status());
        } catch (RuntimeException ex) {
            log.error("Impossible de publier l'événement {} sur RabbitMQ : {}",
                    payload.routingKey(), ex.getMessage());
        }
    }
}
