package com.medilink.eventvolunteer.messaging.producer;

import com.medilink.eventvolunteer.config.RabbitConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "medilink.outbox.enabled", havingValue = "true")
public class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int MAX_ATTEMPTS = 10;
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final TransactionTemplate transactions;

    public OutboxRelay(JdbcTemplate jdbc, RabbitTemplate rabbit, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.transactions = new TransactionTemplate(manager);
    }

    @Scheduled(fixedDelayString = "${medilink.outbox.poll-ms}")
    public void drain() {
        for (int i = 0; i < 20; i++) {
            if (!Boolean.TRUE.equals(transactions.execute(ignored -> publishNext()))) {
                return;
            }
        }
    }

    private boolean publishNext() {
        var pending = jdbc.query("""
                SELECT id, routing_key, payload, attempts FROM event_outbox
                WHERE published_at IS NULL AND attempts < ? AND next_attempt_at <= now()
                ORDER BY next_attempt_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, number) -> new Pending(row.getObject("id", UUID.class), row.getString("routing_key"),
                row.getString("payload"), row.getInt("attempts")), MAX_ATTEMPTS);
        if (pending.isEmpty()) {
            return false;
        }

        Pending event = pending.get(0);
        try {
            publishConfirmed(event);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            int attempts = event.attempts() + 1;
            long delay = Math.min(60, 1L << attempts);
            jdbc.update("""
                    UPDATE event_outbox SET attempts = ?, next_attempt_at = now() + (? * interval '1 second')
                    WHERE id = ?
                    """, attempts, delay, event.id());
            LOG.warn("Outbox {} publication échouée tentative {}/{} ({})",
                    event.id(), attempts, MAX_ATTEMPTS, ex.getClass().getSimpleName());
            return false;
        }

        jdbc.update("UPDATE event_outbox SET published_at = now() WHERE id = ?", event.id());
        LOG.info("RabbitMQ publication confirmée {} {}", event.id(), event.routingKey());
        return true;
    }

    private void publishConfirmed(Pending event) throws Exception {
        var correlation = new CorrelationData(event.id().toString());
        var message = MessageBuilder.withBody(event.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(event.id().toString())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        rabbit.send(RabbitConfig.EVENTS, event.routingKey(), message, correlation);
        var confirm = correlation.getFuture().get(3, TimeUnit.SECONDS);
        if (!confirm.ack() || correlation.getReturned() != null) {
            throw new IllegalStateException("RabbitMQ n’a pas accepté ou routé le message");
        }
    }

    private record Pending(UUID id, String routingKey, String payload, int attempts) {}
}
