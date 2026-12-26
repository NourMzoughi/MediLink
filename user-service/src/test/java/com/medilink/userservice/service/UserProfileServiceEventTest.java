package com.medilink.userservice.service;

import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;
import com.medilink.userservice.event.UserDomainEvent;
import com.medilink.userservice.event.UserEventType;
import com.medilink.userservice.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceEventTest {

    @Mock UserProfileRepository repository;
    @Mock ApplicationEventPublisher publisher;
    @InjectMocks UserProfileService service;

    @Test
    void createUserPublishesUserCreatedEvent() {
        UserProfile input = user(null, "kc-1", "a@medilink.test", UserRole.VOLUNTEER, UserStatus.ACTIVE);
        UserProfile saved = user(10L, "kc-1", "a@medilink.test", UserRole.VOLUNTEER, UserStatus.ACTIVE);
        when(repository.existsByEmail("a@medilink.test")).thenReturn(false);
        when(repository.findByKeycloakId("kc-1")).thenReturn(Optional.empty());
        when(repository.save(input)).thenReturn(saved);

        service.createUser(input);

        ArgumentCaptor<UserDomainEvent> captor = ArgumentCaptor.forClass(UserDomainEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(UserEventType.USER_CREATED);
        assertThat(captor.getValue().userId()).isEqualTo(10L);
        assertThat(captor.getValue().status()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void updateUserWithStatusChangePublishesUpdatedAndStatusChangedEvents() {
        UserProfile existing = user(10L, "kc-1", "a@medilink.test", UserRole.PATIENT, UserStatus.ACTIVE);
        UserProfile details = user(null, null, "a@medilink.test", UserRole.PATIENT, UserStatus.SUSPENDED);
        when(repository.findById(10L)).thenReturn(Optional.of(existing));
        when(repository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        service.updateUser(10L, details);

        ArgumentCaptor<UserDomainEvent> captor = ArgumentCaptor.forClass(UserDomainEvent.class);
        verify(publisher, times(2)).publishEvent(captor.capture());
        List<UserDomainEvent> events = captor.getAllValues();
        assertThat(events.get(0).eventType()).isEqualTo(UserEventType.USER_UPDATED);
        assertThat(events.get(1).eventType()).isEqualTo(UserEventType.USER_STATUS_CHANGED);
        assertThat(events.get(1).previousStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(events.get(1).status()).isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    void updateUserWithoutStatusChangePublishesOnlyUpdatedEvent() {
        UserProfile existing = user(10L, "kc-1", "a@medilink.test", UserRole.PATIENT, UserStatus.ACTIVE);
        UserProfile details = user(null, null, "a@medilink.test", UserRole.PATIENT, UserStatus.ACTIVE);
        when(repository.findById(10L)).thenReturn(Optional.of(existing));
        when(repository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        service.updateUser(10L, details);

        ArgumentCaptor<UserDomainEvent> captor = ArgumentCaptor.forClass(UserDomainEvent.class);
        verify(publisher, times(1)).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(UserEventType.USER_UPDATED);
    }

    @Test
    void deleteUserPublishesUserDeletedEvent() {
        UserProfile existing = user(10L, "kc-1", "a@medilink.test", UserRole.DOCTOR, UserStatus.ACTIVE);
        when(repository.findById(10L)).thenReturn(Optional.of(existing));

        service.deleteUser(10L);

        verify(repository).delete(existing);
        ArgumentCaptor<UserDomainEvent> captor = ArgumentCaptor.forClass(UserDomainEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(UserEventType.USER_DELETED);
        assertThat(captor.getValue().userId()).isEqualTo(10L);
    }

    private static UserProfile user(Long id, String keycloakId, String email, UserRole role, UserStatus status) {
        UserProfile u = new UserProfile();
        u.setId(id);
        u.setKeycloakId(keycloakId);
        u.setFirstName("Demo");
        u.setLastName("User");
        u.setEmail(email);
        u.setRole(role);
        u.setStatus(status);
        return u;
    }
}
