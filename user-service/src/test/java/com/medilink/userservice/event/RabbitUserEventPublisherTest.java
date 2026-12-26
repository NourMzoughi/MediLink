package com.medilink.userservice.event;

import com.medilink.userservice.config.UserEventsProperties;
import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RabbitUserEventPublisherTest {

    @Mock RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publishesPersistentJsonMessageToMedilinkEventsExchange() {
        UserEventsProperties properties = new UserEventsProperties();
        properties.setEnabled(true);
        RabbitUserEventPublisher publisher = new RabbitUserEventPublisher(rabbitTemplate, objectMapper, properties);

        UserDomainEvent event = new UserDomainEvent(
                UserEventType.USER_STATUS_CHANGED, 42L, UserRole.VOLUNTEER,
                UserStatus.INACTIVE, UserStatus.ACTIVE, Instant.parse("2026-12-26T14:15:00Z"));

        publisher.onUserEvent(event);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("medilink.events"), eq("medilink.user.status.changed.v1"), messageCaptor.capture());

        Message msg = messageCaptor.getValue();
        assertThat(msg.getMessageProperties().getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(msg.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(msg.getMessageProperties().getAppId()).isEqualTo("user-service");
        assertThat(msg.getMessageProperties().getMessageId()).isNotBlank();

        JsonNode json = objectMapper.readTree(new String(msg.getBody(), StandardCharsets.UTF_8));
        assertThat(json.path("eventType").asString()).isEqualTo("USER_STATUS_CHANGED");
        assertThat(json.path("schemaVersion").asInt()).isEqualTo(1);
        assertThat(json.path("source").asString()).isEqualTo("user-service");
        assertThat(json.path("userId").asLong()).isEqualTo(42L);
        assertThat(json.path("role").asString()).isEqualTo("VOLUNTEER");
        assertThat(json.path("status").asString()).isEqualTo("INACTIVE");
        assertThat(json.path("previousStatus").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void brokerOutageIsLoggedWithoutThrowing() {
        UserEventsProperties properties = new UserEventsProperties();
        properties.setEnabled(true);
        RabbitUserEventPublisher publisher = new RabbitUserEventPublisher(rabbitTemplate, objectMapper, properties);
        doThrow(new AmqpConnectException(new RuntimeException("Broker down")))
                .when(rabbitTemplate).send(any(), any(), any(Message.class));

        UserDomainEvent event = new UserDomainEvent(
                UserEventType.USER_CREATED, 1L, UserRole.PATIENT, UserStatus.ACTIVE, null, Instant.now());

        assertThatCode(() -> publisher.onUserEvent(event)).doesNotThrowAnyException();
    }
}
