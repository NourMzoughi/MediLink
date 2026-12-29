package com.medilink.userservice.event;

import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UserIntegrationMapperTest {

    @Test
    void mapsUserCreatedWithExpectedRoutingKeyAndVersion() {
        Instant now = Instant.parse("2026-12-26T14:00:00Z");
        UserDomainEvent domain = new UserDomainEvent(
                UserEventType.USER_CREATED, 15L, UserRole.PATIENT, UserStatus.ACTIVE, null, now);

        UserIntegrationEvent integration = UserIntegrationMapper.toIntegrationEvent(domain);

        assertThat(integration.eventId()).isNotNull();
        assertThat(integration.eventType()).isEqualTo(UserEventType.USER_CREATED);
        assertThat(integration.routingKey()).isEqualTo("medilink.user.profile.created.v1");
        assertThat(integration.schemaVersion()).isEqualTo(1);
        assertThat(integration.source()).isEqualTo("user-service");
        assertThat(integration.userId()).isEqualTo(15L);
        assertThat(integration.role()).isEqualTo(UserRole.PATIENT);
        assertThat(integration.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(integration.previousStatus()).isNull();
        assertThat(integration.occurredAt()).isEqualTo(now);
    }

    @Test
    void mapsStatusChangedWithPreviousAndNewStatus() {
        Instant now = Instant.parse("2026-12-26T14:05:00Z");
        UserDomainEvent domain = new UserDomainEvent(
                UserEventType.USER_STATUS_CHANGED, 21L, UserRole.DOCTOR,
                UserStatus.SUSPENDED, UserStatus.ACTIVE, now);

        UserIntegrationEvent integration = UserIntegrationMapper.toIntegrationEvent(domain);

        assertThat(integration.routingKey()).isEqualTo("medilink.user.status.changed.v1");
        assertThat(integration.previousStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(integration.status()).isEqualTo(UserStatus.SUSPENDED);
    }
}
