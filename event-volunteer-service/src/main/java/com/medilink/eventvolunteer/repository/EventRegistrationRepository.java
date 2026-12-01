package com.medilink.eventvolunteer.repository;

import com.medilink.eventvolunteer.entity.EventRegistration;
import com.medilink.eventvolunteer.enums.RegistrationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EventRegistrationRepository
        extends JpaRepository<EventRegistration, Long> {

    Optional<EventRegistration> findByEventIdAndUserId(
            Long eventId, Long userId);

    long countByEventIdAndStatus(
            Long eventId, RegistrationStatus status);
    long countByEventId(Long eventId);
    @Query("SELECT r.event.id FROM EventRegistration r WHERE r.id = :id")
    Optional<Long> findEventIdByRegistrationId(@Param("id") Long id);
}
