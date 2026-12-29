package tn.esprit.donsang;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tn.esprit.donsang.config.RabbitMQConfig;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class BloodBrokerTest {
    @Container static final RabbitMQContainer broker = new RabbitMQContainer("rabbitmq:4.2-management");
    @DynamicPropertySource
    static void rabbit(DynamicPropertyRegistry properties) {
        properties.add("spring.rabbitmq.host", broker::getHost);
        properties.add("spring.rabbitmq.port", broker::getAmqpPort);
        properties.add("spring.rabbitmq.username", broker::getAdminUsername);
        properties.add("spring.rabbitmq.password", broker::getAdminPassword);
    }

    @Autowired RabbitTemplate rabbit;
    @Autowired JdbcTemplate jdbc;

    @Test
    void poisonMessagesAreDeadLetteredWithoutInboxCommit() {
        UUID id = UUID.randomUUID();
        for (String body : new String[]{"{", """
                {"eventId":"%s","schemaVersion":99,"eventType":"HealthEventPublished"}
                """.formatted(id)}) {
            rabbit.send("medilink.events", RabbitMQConfig.KEY, new Message(body.getBytes(StandardCharsets.UTF_8)));
            var dead = rabbit.receive(RabbitMQConfig.QUEUE + ".dlq", 15000);
            assertThat(dead).isNotNull();
            assertThat(dead.getBody()).isEqualTo(body.getBytes(StandardCharsets.UTF_8));
            assertThat(dead.getMessageProperties().getHeaders()).containsKey("x-death");
        }
        assertThat(jdbc.queryForObject("select count(*) from blood_event_inbox where message_id=?", Integer.class, id)).isZero();
    }
}
