
package com.medilink.eventvolunteer.entity;

import com.medilink.eventvolunteer.enums.ApplicationStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "volunteer_applications",
        indexes = {@Index(name = "idx_volunteer_applications_status", columnList = "mission_id,status"),
                @Index(name = "idx_volunteer_applications_user", columnList = "user_id")},
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mission_user",
                columnNames = {"mission_id", "user_id"}
        )
)
public class VolunteerApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mission_id", nullable = false)
    private VolunteerMission mission;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime appliedAt = LocalDateTime.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status =
            ApplicationStatus.PENDING;

    @Column(nullable = false)
    private Integer hoursCompleted = 0;

    public VolunteerApplication() {
    }

    // Générer les getters et setters avec Alt + Insert

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public VolunteerMission getMission() {
        return mission;
    }

    public void setMission(VolunteerMission mission) {
        this.mission = mission;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public LocalDateTime getAppliedAt() {
        return appliedAt;
    }

    public void setAppliedAt(LocalDateTime appliedAt) {
        this.appliedAt = appliedAt;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public Integer getHoursCompleted() {
        return hoursCompleted;
    }

    public void setHoursCompleted(Integer hoursCompleted) {
        this.hoursCompleted = hoursCompleted;
    }
}
