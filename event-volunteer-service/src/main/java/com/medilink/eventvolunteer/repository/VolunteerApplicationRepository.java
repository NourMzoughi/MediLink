package com.medilink.eventvolunteer.repository;

import com.medilink.eventvolunteer.entity.VolunteerApplication;
import com.medilink.eventvolunteer.enums.ApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VolunteerApplicationRepository
        extends JpaRepository<VolunteerApplication, Long> {

    Optional<VolunteerApplication> findByMissionIdAndUserId(
            Long missionId, Long userId);

    long countByMissionIdAndStatus(
            Long missionId, ApplicationStatus status);

    @Query("SELECT a.mission.id FROM VolunteerApplication a WHERE a.id = :id")
    Optional<Long> findMissionIdByApplicationId(@Param("id") Long id);
    long countByMissionId(Long missionId);
}
