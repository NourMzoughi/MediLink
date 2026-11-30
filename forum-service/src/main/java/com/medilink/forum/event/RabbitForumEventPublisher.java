package com.medilink.forum.event;

import com.medilink.forum.config.ForumProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Étape 9 : envoie chaque ForumEvent dans l'exchange RabbitMQ "forum.exchange"
 * une fois la transaction validée (pas d'événement pour une écriture annulée).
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
        try {
            rabbitTemplate.convertAndSend(properties.getEvents().getExchange(), event.routingKey(), event);
            log.info("Événement publié sur RabbitMQ [{}] : {}", event.routingKey(), event);
        } catch (AmqpException ex) {
            // La donnée est déjà enregistrée : on ne fait pas échouer la requête si le broker est indisponible.
            log.error("Impossible de publier l'événement {} sur RabbitMQ : {}", event.routingKey(), ex.getMessage());
        }
    }
}
