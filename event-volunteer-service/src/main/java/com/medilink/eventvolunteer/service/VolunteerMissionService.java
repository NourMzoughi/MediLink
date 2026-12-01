package com.medilink.eventvolunteer.service;

import com.medilink.eventvolunteer.entity.HealthEvent;
import com.medilink.eventvolunteer.entity.VolunteerMission;
import com.medilink.eventvolunteer.enums.ApplicationStatus;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.repository.HealthEventRepository;
import com.medilink.eventvolunteer.repository.VolunteerMissionRepository;
import com.medilink.eventvolunteer.repository.VolunteerApplicationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class VolunteerMissionService {

    private final VolunteerMissionRepository missionRepository;
    private final HealthEventRepository eventRepository;
    private final VolunteerApplicationRepository applicationRepository;
    private final MissionLocks locks;

    public VolunteerMissionService(
            VolunteerMissionRepository missionRepository,
            HealthEventRepository eventRepository,
            VolunteerApplicationRepository applicationRepository, MissionLocks locks) {

        this.missionRepository = missionRepository;
        this.eventRepository = eventRepository;
        this.applicationRepository = applicationRepository;
        this.locks = locks;
    }

    @Transactional(readOnly = true)
    public List<VolunteerMission> findAll() {
        return missionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public VolunteerMission findById(Long id) {
        return missionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Mission introuvable : " + id));
    }

    // Créer une mission
    @Transactional
    public VolunteerMission create(
            Long eventId, VolunteerMission mission) {

        HealthEvent event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + eventId));

        validateMission(mission, event);

        mission.setId(null);
        mission.setEvent(event);

        return missionRepository.save(mission);
    }

    // Modifier une mission
    @Transactional
    public VolunteerMission update(
            Long id, Long eventId, VolunteerMission updated) {

        VolunteerMission existing = locks.lockMission(id);

        if (!existing.getEvent().getId().equals(eventId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Impossible de changer l’événement associé");
        }
        validateMission(updated, existing.getEvent());

        if (!existing.getStartTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Impossible de modifier une mission déjà commencée");
        }

        long accepted = applicationRepository
                .countByMissionIdAndStatus(
                        id, ApplicationStatus.ACCEPTED);

        if (updated.getRequiredVolunteers() < accepted) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Le nombre de bénévoles requis ne peut pas "
                            + "être inférieur au nombre accepté : "
                            + accepted);
        }

        existing.setTitle(updated.getTitle());
        existing.setDescription(updated.getDescription());
        existing.setRequiredVolunteers(
                updated.getRequiredVolunteers());
        existing.setStartTime(updated.getStartTime());
        existing.setEndTime(updated.getEndTime());

        return missionRepository.save(existing);
    }

    // Supprimer une mission
    @Transactional
    public void delete(Long id) {

        VolunteerMission mission = locks.lockMission(id);

        if (applicationRepository.countByMissionId(id) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Impossible de supprimer une mission "
                            + "avec des candidatures");
        }

        missionRepository.delete(mission);
    }

    // Validation des règles métier
    private void validateMission(
            VolunteerMission mission, HealthEvent event) {

        if (event.getStatus() == EventStatus.CANCELLED
                || event.getStatus() == EventStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "L'événement est annulé ou terminé");
        }

        if (mission.getTitle() == null
                || mission.getTitle().isBlank()
                || mission.getTitle().length() > 150) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le titre doit contenir entre 1 et 150 caractères");
        }

        if (mission.getRequiredVolunteers() == null
                || mission.getRequiredVolunteers() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le nombre de bénévoles doit être positif");
        }

        if (mission.getStartTime() == null
                || mission.getEndTime() == null
                || !mission.getEndTime().isAfter(
                mission.getStartTime())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dates de mission invalides");
        }

        if (!mission.getStartTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La mission doit commencer dans le futur");
        }

        if (mission.getStartTime().isBefore(event.getStartDate())
                || mission.getEndTime().isAfter(event.getEndDate())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La mission doit se dérouler pendant l'événement");
        }
    }
}
