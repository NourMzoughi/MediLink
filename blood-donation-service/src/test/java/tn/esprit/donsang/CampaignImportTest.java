package tn.esprit.donsang;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tn.esprit.donsang.messaging.consumer.HealthEventConsumer;
import tn.esprit.donsang.repository.CampagneSanteRepository;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CampaignImportTest {
    @Autowired HealthEventConsumer consumer;
    @Autowired CampagneSanteRepository campaigns;
    @Autowired JdbcTemplate jdbc;

    Message message(UUID id, long source, String type, String title) {
        String body = """
                {"eventId":"%s","eventType":"HealthEventPublished","schemaVersion":1,
                 "occurredAt":"2030-01-01T00:00:00Z","healthEventId":%d,"healthEvent":{
                 "type":"%s","title":"%s","city":"Tunis","location":"",
                 "startDate":"2030-01-01T08:00:00","endDate":"2030-01-02T12:00:00"}}
                """.formatted(id, source, type, title);
        return new Message(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void duplicateDeliveryAndSecondPublicationCreateOneCampaign() throws Exception {
        long source = 775001L;
        var first = message(UUID.randomUUID(), source, "BLOOD_DONATION", "Collecte");
        consumer.receive(first);
        consumer.receive(first);
        consumer.receive(message(UUID.randomUUID(), source, "BLOOD_DONATION", "Collecte"));
        assertThat(campaigns.findAll().stream().filter(c -> Long.valueOf(source).equals(c.getSourceEventId())))
                .singleElement().satisfies(c -> {
                    assertThat(c.getLieu()).isEqualTo("Tunis");
                    assertThat(c.getObjectifDons()).isNull();
                });
    }

    @Test
    void invalidCampaignRollsBackInboxAndOtherTypesAreIgnored() throws Exception {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> consumer.receive(message(id, 775002L, "BLOOD_DONATION", "")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("select count(*) from blood_event_inbox where message_id=?", Integer.class, id)).isZero();
        consumer.receive(message(id, 775002L, "AWARENESS", "Forum"));
        assertThat(campaigns.existsBySourceEventId(775002L)).isFalse();
    }
}
