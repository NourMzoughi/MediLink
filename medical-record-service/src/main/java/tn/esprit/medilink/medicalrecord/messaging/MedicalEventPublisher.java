package tn.esprit.medilink.medicalrecord.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Asynchronous communication: publishes domain events to RabbitMQ once the DB transaction is committed.
 * If the broker is down the error is logged and the REST call still succeeds.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicalEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Value("${app.messaging.exchange}")
    private String exchange;

    public void publish(String routingKey, Long recordId, Long patientId, Map<String, Object> data) {
        MedicalEvent event = new MedicalEvent(routingKey, recordId, patientId, data, LocalDateTime.now());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(routingKey, event);
                }
            });
        } else {
            send(routingKey, event);
        }
    }

    private void send(String routingKey, MedicalEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
            log.info("Event published [{}] record={}", routingKey, event.recordId());
        } catch (Exception e) {
            log.warn("RabbitMQ unavailable, event [{}] not published: {}", routingKey, e.getMessage());
        }
    }
}
