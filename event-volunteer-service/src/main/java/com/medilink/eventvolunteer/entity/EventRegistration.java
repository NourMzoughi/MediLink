package com.medilink.eventvolunteer.entity;

import com.medilink.eventvolunteer.enums.RegistrationStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "event_registrations",
        indexes = {@Index(name = "idx_event_registrations_status", columnList = "event_id,status"),
                @Index(name = "idx_event_registrations_user", columnList = "user_id")},
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"event_id", "user_id"}
        )
)
public class EventRegistration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private HealthEvent event;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime registeredAt =
            LocalDateTime.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RegistrationStatus status =
            RegistrationStatus.PENDING;

    public EventRegistration() {
    }

    // Générer les getters et setters avec Alt + Insert

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public HealthEvent getEvent() {
        return event;
    }

    public void setEvent(HealthEvent event) {
        this.event = event;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public LocalDateTime getRegisteredAt() {
        return registeredAt;
    }

    public void setRegisteredAt(LocalDateTime registeredAt) {
        this.registeredAt = registeredAt;
    }

    public RegistrationStatus getStatus() {
        return status;
    }

    public void setStatus(RegistrationStatus status) {
        this.status = status;
    }
}
