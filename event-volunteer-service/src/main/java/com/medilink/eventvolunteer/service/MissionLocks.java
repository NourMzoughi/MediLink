package com.medilink.eventvolunteer.service;

import com.medilink.eventvolunteer.entity.VolunteerMission;
import com.medilink.eventvolunteer.repository.HealthEventRepository;
import com.medilink.eventvolunteer.repository.VolunteerMissionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Component
class MissionLocks {

    private final HealthEventRepository events;
    private final VolunteerMissionRepository missions;

    MissionLocks(HealthEventRepository events, VolunteerMissionRepository missions) {
        this.events = events;
        this.missions = missions;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public VolunteerMission lockMission(Long missionId) {
        // Read only the FK here so Hibernate does not cache the event before the lock.
        long eventId = missions.findEventIdByMissionId(missionId).orElseThrow(() -> missing(missionId));
        events.findByIdForUpdate(eventId).orElseThrow(() -> missing(missionId));
        return missions.findByIdForUpdate(missionId).orElseThrow(() -> missing(missionId));
    }

    private ResponseStatusException missing(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Mission introuvable : " + id);
    }
}
