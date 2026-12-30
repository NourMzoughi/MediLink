package com.medilink.eventvolunteer.service;

import com.medilink.eventvolunteer.entity.HealthEvent;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.enums.RegistrationStatus;
import com.medilink.eventvolunteer.repository.HealthEventRepository;
import com.medilink.eventvolunteer.repository.EventRegistrationRepository;
import com.medilink.eventvolunteer.repository.VolunteerMissionRepository;

import com.medilink.eventvolunteer.client.UserDirectory;
import com.medilink.eventvolunteer.messaging.event.DomainEventType;
import com.medilink.eventvolunteer.messaging.producer.EventOutbox;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class HealthEventService {

    private final HealthEventRepository eventRepository;
    private final EventRegistrationRepository registrationRepository;
    private final VolunteerMissionRepository missionRepository;
    private final UserDirectory users;
    private final EventOutbox outbox;
    private final TransactionTemplate writes;

    public HealthEventService(
            HealthEventRepository eventRepository,
            EventRegistrationRepository registrationRepository,
            VolunteerMissionRepository missionRepository,
            UserDirectory users,
            EventOutbox outbox,
            PlatformTransactionManager transactions) {

        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.missionRepository = missionRepository;
        this.users = users;
        this.outbox = outbox;
        this.writes = new TransactionTemplate(transactions);
    }

    @Transactional(readOnly = true)
    public List<HealthEvent> findAll() {
        return eventRepository.findAll();
    }

    @Transactional(readOnly = true)
    public HealthEvent findById(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + id));
    }

    public HealthEvent create(HealthEvent event) {
        validateEvent(event);
        users.requireActive(event.getOrganizerId());
        return writes.execute(transaction -> persistNewEvent(event));
    }

    private HealthEvent persistNewEvent(HealthEvent event) {
        event.setId(null);
        event.setStatus(EventStatus.DRAFT);

        return eventRepository.save(event);
    }

    @Transactional
    public HealthEvent update(Long id, HealthEvent updated) {

        HealthEvent existing = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + id));

        validateEvent(updated);

        long confirmed = registrationRepository.countByEventIdAndStatus(
                id, RegistrationStatus.CONFIRMED);

        if (updated.getCapacity() < confirmed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La capacité ne peut pas être inférieure au nombre "
                            + "de participants confirmés : " + confirmed);
        }

        if (missionRepository.countByEventId(id) > 0
                && (!existing.getStartDate().equals(updated.getStartDate())
                || !existing.getEndDate().equals(updated.getEndDate()))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Impossible de modifier les dates : "
                            + "des missions sont associées à cet événement");
        }

        existing.setTitle(updated.getTitle());
        existing.setDescription(updated.getDescription());
        existing.setType(updated.getType());
        existing.setCity(updated.getCity());
        existing.setLocation(updated.getLocation());
        existing.setStartDate(updated.getStartDate());
        existing.setEndDate(updated.getEndDate());
        existing.setCapacity(updated.getCapacity());

        // Le statut et l'organisateur ne sont pas modifiés ici.
        // Ils seront gérés par des opérations sécurisées dédiées.

        return eventRepository.save(existing);
    }

    @Transactional
    public HealthEvent changeStatus(Long id, EventStatus status) {

        HealthEvent event = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + id));

        if (status == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Statut obligatoire");
        }

        EventStatus current = event.getStatus();

        boolean allowed =
                (current == EventStatus.DRAFT
                        && (status == EventStatus.PUBLISHED
                        || status == EventStatus.CANCELLED))
                        || (current == EventStatus.PUBLISHED
                        && (status == EventStatus.CANCELLED
                        || status == EventStatus.COMPLETED));

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Transition de statut non autorisée");
        }

        if (status == EventStatus.PUBLISHED) {
            validateEvent(event);

            if (!event.getStartDate().isAfter(
                    java.time.LocalDateTime.now())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Impossible de publier un événement déjà commencé");
            }
        }

        if (status == EventStatus.COMPLETED
                && event.getEndDate().isAfter(
                java.time.LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "L'événement n'est pas encore terminé");
        }

        event.setStatus(status);
        if (status == EventStatus.PUBLISHED) {
            outbox.enqueue(DomainEventType.HealthEventPublished, event);
        } else if (status == EventStatus.CANCELLED) {
            outbox.enqueue(DomainEventType.HealthEventCancelled, event);
        }
        return eventRepository.save(event);
    }

    @Transactional
    public void delete(Long id) {

        HealthEvent event = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + id));

        if (registrationRepository.countByEventId(id) > 0
                || missionRepository.countByEventId(id) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Impossible de supprimer un événement "
                            + "avec des inscriptions ou des missions");
        }

        eventRepository.delete(event);
    }

    private void validateEvent(HealthEvent event) {

        if (event.getTitle() == null
                || event.getTitle().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Titre obligatoire");
        }

        if (event.getCity() == null
                || event.getCity().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ville obligatoire");
        }

        if (event.getType() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Type d'événement obligatoire");
        }

        if (event.getOrganizerId() == null
                || event.getOrganizerId() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Organisateur invalide");
        }

        if (event.getStartDate() == null
                || event.getEndDate() == null
                || !event.getEndDate().isAfter(event.getStartDate())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dates de l'événement invalides");
        }

        if (event.getCapacity() == null
                || event.getCapacity() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La capacité doit être supérieure à zéro");
        }
    }
}
