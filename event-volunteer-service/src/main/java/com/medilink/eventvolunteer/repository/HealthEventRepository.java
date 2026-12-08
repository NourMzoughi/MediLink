package com.medilink.eventvolunteer.repository;

import com.medilink.eventvolunteer.entity.HealthEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HealthEventRepository
        extends JpaRepository<HealthEvent, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM HealthEvent e WHERE e.id = :id")
    Optional<HealthEvent> findByIdForUpdate(@Param("id") Long id);
}
