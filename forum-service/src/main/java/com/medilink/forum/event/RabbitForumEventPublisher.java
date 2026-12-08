package com.medilink.forum.event;

import com.medilink.forum.config.ForumProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Communication asynchrone : envoie chaque événement du forum sur l'exchange commun
 * "medilink.events" (clés medilink.forum.*.v1), une fois la transaction validée.
 * Ni Événement & Volontariat ni Notification ne sont attendus : la requête HTTP répond tout de suite.
 * Actif si forum.events.enabled=true.
 */
@Component
@ConditionalOnProperty(prefix = "forum.events", name = "enabled", havingValue = "true")
public class RabbitForumEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitForumEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ForumProperties properties;

    public RabbitForumEventPublisher(RabbitTemplate rabbitTemplate, ForumProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onForumEvent(ForumEvent event) {
        for (ForumIntegrationEvent message : ForumIntegrationMapper.toIntegrationEvents(event)) {
            try {
                rabbitTemplate.convertAndSend(properties.getEvents().getExchange(), message.routingKey(), message, m -> {
                    m.getMessageProperties().setMessageId(message.eventId().toString());
                    m.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    m.getMessageProperties().setAppId(ForumIntegrationEvent.SOURCE);
                    return m;
                });
                log.info("Événement publié sur RabbitMQ [{}] {} : {}", message.routingKey(), message.eventId(), message);
            } catch (AmqpException ex) {
                // La donnée est déjà enregistrée : on ne fait pas échouer la requête si le broker est indisponible.
                log.error("Impossible de publier l'événement {} sur RabbitMQ : {}", message.routingKey(), ex.getMessage());
            }
        }
    }
}
