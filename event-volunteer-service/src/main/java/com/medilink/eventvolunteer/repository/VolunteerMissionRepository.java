package com.medilink.eventvolunteer.repository;

import com.medilink.eventvolunteer.entity.VolunteerMission;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VolunteerMissionRepository
        extends JpaRepository<VolunteerMission, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM VolunteerMission m WHERE m.id = :id")
    Optional<VolunteerMission> findByIdForUpdate(@Param("id") Long id);
    @Query("SELECT m.event.id FROM VolunteerMission m WHERE m.id = :id")
    Optional<Long> findEventIdByMissionId(@Param("id") Long id);

    long countByEventId(Long eventId);
}
