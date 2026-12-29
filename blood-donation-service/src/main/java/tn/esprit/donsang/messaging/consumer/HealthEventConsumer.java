package tn.esprit.donsang.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.esprit.donsang.config.RabbitMQConfig;
import tn.esprit.donsang.entity.*;
import tn.esprit.donsang.messaging.event.HealthEventPublishedMessage;
import tn.esprit.donsang.repository.CampagneSanteRepository;
import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class HealthEventConsumer {
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final CampagneSanteRepository campaigns;

    @Transactional
    @RabbitListener(queues = RabbitMQConfig.QUEUE)
    public void receive(Message delivery) throws IOException {
        var event = json.readValue(delivery.getBody(), HealthEventPublishedMessage.class);
        if (event == null || event.schemaVersion() != 1 || event.eventId() == null
                || !"HealthEventPublished".equals(event.eventType()) || event.occurredAt() == null
                || event.healthEventId() == null || event.healthEventId() <= 0 || event.healthEvent() == null
                || blank(event.healthEvent().type())) {
            throw new IllegalArgumentException("Invalid or incomplete HealthEventPublished v1");
        }
        if (jdbc.queryForObject("select count(*) from blood_event_inbox where message_id=?",
                Integer.class, event.eventId()) > 0) {
            log.info("Duplicate message {}", event.eventId());
            return;
        }
        jdbc.update("insert into blood_event_inbox(message_id, source_event_id) values (?, ?)",
                event.eventId(), event.healthEventId());
        var data = event.healthEvent();
        if (!"BLOOD_DONATION".equals(data.type()) || campaigns.existsBySourceEventId(event.healthEventId())) {
            log.info("Processed {} without a new campaign for {}", event.eventId(), event.healthEventId());
            return;
        }
        String place = blank(data.location()) ? data.city() : data.location();
        if (blank(data.title()) || blank(place) || data.startDate() == null || data.endDate() == null
                || !data.endDate().isAfter(data.startDate())) {
            throw new IllegalArgumentException("Invalid blood donation campaign data");
        }
        String description = data.description();
        var campaign = CampagneSante.builder().sourceEventId(event.healthEventId()).titre(data.title())
                .description(description == null || description.length() <= 1000 ? description : description.substring(0, 1000))
                .lieu(place).type(TypeCampagne.DON_DE_SANG).statut(StatutCampagne.PLANIFIEE)
                .dateDebut(data.startDate().toLocalDate()).dateFin(data.endDate().toLocalDate()).build();
        campaigns.saveAndFlush(campaign);
        log.info("Imported message {} healthEventId={} campaignId={}", event.eventId(), event.healthEventId(), campaign.getId());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
