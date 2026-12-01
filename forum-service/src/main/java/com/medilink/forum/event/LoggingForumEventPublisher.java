package com.medilink.forum.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Utilisé quand RabbitMQ est désactivé (forum.events.enabled=false) : les événements sont seulement journalisés. */
@Component
@ConditionalOnProperty(prefix = "forum.events", name = "enabled", havingValue = "false", matchIfMissing = true)
public class LoggingForumEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingForumEventPublisher.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onForumEvent(ForumEvent event) {
        for (ForumIntegrationEvent message : ForumIntegrationMapper.toIntegrationEvents(event)) {
            log.info("[événement non publié - RabbitMQ désactivé] {} : {}", message.routingKey(), message);
        }
    }
}
