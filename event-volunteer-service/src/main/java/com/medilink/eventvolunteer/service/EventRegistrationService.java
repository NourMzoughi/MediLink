package com.medilink.eventvolunteer.service;

import com.medilink.eventvolunteer.entity.EventRegistration;
import com.medilink.eventvolunteer.entity.HealthEvent;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.enums.RegistrationStatus;
import com.medilink.eventvolunteer.repository.EventRegistrationRepository;
import com.medilink.eventvolunteer.repository.HealthEventRepository;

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
public class EventRegistrationService {

    private final EventRegistrationRepository registrationRepository;
    private final HealthEventRepository eventRepository;
    private final UserDirectory users;
    private final EventOutbox outbox;
    private final TransactionTemplate writes;

    public EventRegistrationService(
            EventRegistrationRepository registrationRepository,
            HealthEventRepository eventRepository,
            UserDirectory users,
            EventOutbox outbox,
            PlatformTransactionManager transactions) {
        this.registrationRepository = registrationRepository;
        this.eventRepository = eventRepository;
        this.users = users;
        this.outbox = outbox;
        this.writes = new TransactionTemplate(transactions);
    }

    @Transactional(readOnly = true)
    public List<EventRegistration> findAll() {
        return registrationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public EventRegistration findById(Long id) {
        return registrationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Inscription introuvable : " + id));
    }

    // Inscrire un utilisateur à un événement
    public EventRegistration register(Long eventId, Long userId) {

        if (userId == null || userId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Identifiant utilisateur invalide");
        }
        users.requireActive(userId);
        return writes.execute(transaction -> registerValidatedUser(eventId, userId));
    }

    private EventRegistration registerValidatedUser(Long eventId, Long userId) {
        HealthEvent event = lockEvent(eventId);
        validateOpenEvent(event);

        var existing = registrationRepository
                .findByEventIdAndUserId(eventId, userId);

        if (existing.isPresent()) {
            EventRegistration registration = existing.get();

            if (registration.getStatus() != RegistrationStatus.CANCELLED) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Utilisateur déjà inscrit à cet événement");
            }

            registration.setStatus(RegistrationStatus.PENDING);
            registration.setRegisteredAt(LocalDateTime.now());

            return registrationRepository.save(registration);
        }

        EventRegistration registration = new EventRegistration();
        registration.setEvent(event);
        registration.setUserId(userId);
        registration.setRegisteredAt(LocalDateTime.now());
        registration.setStatus(RegistrationStatus.PENDING);

        return registrationRepository.save(registration);
    }

    // Confirmer une inscription en respectant la capacité
    @Transactional
    public EventRegistration confirm(Long id) {

        HealthEvent event = lockEventForRegistration(id);
        validateOpenEvent(event);

        EventRegistration registration = findById(id);

        if (registration.getStatus() != RegistrationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seule une inscription en attente peut être confirmée");
        }

        long confirmed = registrationRepository
                .countByEventIdAndStatus(
                        event.getId(),
                        RegistrationStatus.CONFIRMED);

        if (confirmed >= event.getCapacity()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Capacité maximale de l'événement atteinte");
        }

        registration.setStatus(RegistrationStatus.CONFIRMED);
        outbox.enqueue(DomainEventType.EventRegistrationConfirmed, registration);

        return registrationRepository.save(registration);
    }

    // Annuler une inscription
    @Transactional
    public EventRegistration cancel(Long id) {

        lockEventForRegistration(id);

        EventRegistration registration = findById(id);

        if (registration.getStatus() == RegistrationStatus.CANCELLED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Inscription déjà annulée");
        }

        registration.setStatus(RegistrationStatus.CANCELLED);
        outbox.enqueue(DomainEventType.EventRegistrationCancelled, registration);

        return registrationRepository.save(registration);
    }

    // Verrouiller l'événement pendant une opération
    private HealthEvent lockEvent(Long eventId) {
        return eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Événement introuvable : " + eventId));
    }

    // Vérifier si les inscriptions sont ouvertes
    private void validateOpenEvent(HealthEvent event) {

        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Les inscriptions sont fermées");
        }

        if (!event.getStartDate().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cet événement a déjà commencé");
        }
    }
    private HealthEvent lockEventForRegistration(Long id) {

        Long eventId = registrationRepository
                .findEventIdByRegistrationId(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Inscription introuvable : " + id));

        return lockEvent(eventId);
    }
}
