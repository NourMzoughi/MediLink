package com.medilink.userservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Journalise les événements utilisateur lorsque la publication RabbitMQ est désactivée (user.events.enabled=false).
 */
@Component
@ConditionalOnProperty(prefix = "user.events", name = "enabled", havingValue = "false", matchIfMissing = true)
public class LoggingUserEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingUserEventPublisher.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserEvent(UserDomainEvent event) {
        log.debug("Événement utilisateur (RabbitMQ désactivé) [{}] userId={} status={}",
                event.eventType().routingKey(), event.userId(), event.status());
    }
}
