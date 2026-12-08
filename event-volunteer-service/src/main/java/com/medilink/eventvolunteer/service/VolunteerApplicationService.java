package com.medilink.eventvolunteer.service;

import com.medilink.eventvolunteer.entity.VolunteerApplication;
import com.medilink.eventvolunteer.entity.VolunteerMission;
import com.medilink.eventvolunteer.enums.ApplicationStatus;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.repository.VolunteerApplicationRepository;

import com.medilink.eventvolunteer.client.UserDirectory;
import com.medilink.eventvolunteer.messaging.event.DomainEventType;
import com.medilink.eventvolunteer.messaging.producer.EventOutbox;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class VolunteerApplicationService {

    private final VolunteerApplicationRepository applicationRepository;
    private final MissionLocks locks;
    private final UserDirectory users;
    private final EventOutbox outbox;
    private final TransactionTemplate writes;

    public VolunteerApplicationService(
            VolunteerApplicationRepository applicationRepository,
            MissionLocks locks,
            UserDirectory users,
            EventOutbox outbox,
            PlatformTransactionManager transactions) {
        this.applicationRepository = applicationRepository;
        this.locks = locks;
        this.users = users;
        this.outbox = outbox;
        this.writes = new TransactionTemplate(transactions);
    }

    @Transactional(readOnly = true)
    public List<VolunteerApplication> findAll() {
        return applicationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public VolunteerApplication findById(Long id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Candidature introuvable : " + id));
    }

    // Postuler à une mission
    public VolunteerApplication apply(Long missionId, Long userId) {

        if (userId == null || userId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Identifiant utilisateur invalide");
        }
        users.requireActive(userId);
        return writes.execute(transaction -> applyForValidatedUser(missionId, userId));
    }

    private VolunteerApplication applyForValidatedUser(Long missionId, Long userId) {
        VolunteerMission mission = locks.lockMission(missionId);
        validateOpenMission(mission);

        var existing = applicationRepository
                .findByMissionIdAndUserId(missionId, userId);

        if (existing.isPresent()) {
            VolunteerApplication application = existing.get();

            if (application.getStatus() != ApplicationStatus.CANCELLED) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Utilisateur déjà candidat à cette mission");
            }

            application.setStatus(ApplicationStatus.PENDING);
            application.setAppliedAt(LocalDateTime.now());
            application.setHoursCompleted(0);

            return applicationRepository.save(application);
        }

        VolunteerApplication application = new VolunteerApplication();
        application.setMission(mission);
        application.setUserId(userId);
        application.setAppliedAt(LocalDateTime.now());
        application.setStatus(ApplicationStatus.PENDING);
        application.setHoursCompleted(0);

        return applicationRepository.save(application);
    }

    // Accepter une candidature
    @Transactional
    public VolunteerApplication accept(Long id) {

        VolunteerMission mission = lockMissionForApplication(id);
        validateOpenMission(mission);

        VolunteerApplication application = findById(id);

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seule une candidature en attente peut être acceptée");
        }

        long accepted = applicationRepository
                .countByMissionIdAndStatus(
                        mission.getId(),
                        ApplicationStatus.ACCEPTED);

        if (accepted >= mission.getRequiredVolunteers()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Nombre maximal de bénévoles atteint");
        }

        application.setStatus(ApplicationStatus.ACCEPTED);
        outbox.enqueue(DomainEventType.VolunteerApplicationAccepted, application);
        return applicationRepository.save(application);
    }

    // Refuser une candidature
    @Transactional
    public VolunteerApplication reject(Long id) {

        lockMissionForApplication(id);
        VolunteerApplication application = findById(id);

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seule une candidature en attente peut être refusée");
        }

        application.setStatus(ApplicationStatus.REJECTED);
        outbox.enqueue(DomainEventType.VolunteerApplicationRejected, application);
        return applicationRepository.save(application);
    }

    // Annuler une candidature
    @Transactional
    public VolunteerApplication cancel(Long id) {

        lockMissionForApplication(id);
        VolunteerApplication application = findById(id);

        if (application.getStatus() == ApplicationStatus.CANCELLED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Candidature déjà annulée");
        }

        application.setStatus(ApplicationStatus.CANCELLED);
        outbox.enqueue(DomainEventType.VolunteerApplicationCancelled, application);
        return applicationRepository.save(application);
    }

    // Verrouiller la mission liée à une candidature
    private VolunteerMission lockMissionForApplication(Long id) {

        Long missionId = applicationRepository
                .findMissionIdByApplicationId(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Candidature introuvable : " + id));

        return locks.lockMission(missionId);
    }

    // Vérifier que la mission accepte des candidatures
    private void validateOpenMission(VolunteerMission mission) {

        if (mission.getEvent().getStatus() != EventStatus.PUBLISHED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "L'événement n'est pas publié");
        }

        if (!mission.getStartTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La mission a déjà commencé");
        }
    }
}
