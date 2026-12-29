package com.medilink.userservice.service;

import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.entity.UserStatus;
import com.medilink.userservice.event.UserDomainEvent;
import com.medilink.userservice.event.UserEventType;
import com.medilink.userservice.exception.ResourceNotFoundException;
import com.medilink.userservice.repository.UserProfileRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;
    private final ApplicationEventPublisher eventPublisher;

    public UserProfileService(UserProfileRepository userProfileRepository,
                              ApplicationEventPublisher eventPublisher) {
        this.userProfileRepository = userProfileRepository;
        this.eventPublisher = eventPublisher;
    }

    // Create
    @Transactional
    public UserProfile createUser(UserProfile user) {

        if (userProfileRepository.existsByEmail(user.getEmail())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Un utilisateur avec cet email existe déjà"
            );
        }

        if (userProfileRepository.findByKeycloakId(user.getKeycloakId()).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Un utilisateur avec ce Keycloak ID existe déjà"
            );
        }

        UserProfile saved = userProfileRepository.save(user);
        eventPublisher.publishEvent(new UserDomainEvent(
                UserEventType.USER_CREATED,
                saved.getId(),
                saved.getRole(),
                saved.getStatus(),
                null,
                Instant.now()
        ));
        return saved;
    }

    // Read all
    public List<UserProfile> getAllUsers() {
        return userProfileRepository.findAll();
    }

    // Read by ID
    public UserProfile getUserById(Long id) {
        return userProfileRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with ID: " + id));
    }

    // Update
    @Transactional
    public UserProfile updateUser(Long id, UserProfile userDetails) {
        UserProfile user = getUserById(id);

        if (!user.getEmail().equals(userDetails.getEmail())
                && userProfileRepository.existsByEmail(userDetails.getEmail())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cet email est déjà utilisé par un autre utilisateur"
            );
        }

        UserStatus previousStatus = user.getStatus();

        user.setFirstName(userDetails.getFirstName());
        user.setLastName(userDetails.getLastName());
        user.setEmail(userDetails.getEmail());
        user.setPhone(userDetails.getPhone());
        user.setCity(userDetails.getCity());
        user.setRole(userDetails.getRole());
        user.setStatus(userDetails.getStatus());

        UserProfile saved = userProfileRepository.save(user);
        Instant now = Instant.now();

        eventPublisher.publishEvent(new UserDomainEvent(
                UserEventType.USER_UPDATED,
                saved.getId(),
                saved.getRole(),
                saved.getStatus(),
                null,
                now
        ));

        if (!Objects.equals(previousStatus, saved.getStatus())) {
            eventPublisher.publishEvent(new UserDomainEvent(
                    UserEventType.USER_STATUS_CHANGED,
                    saved.getId(),
                    saved.getRole(),
                    saved.getStatus(),
                    previousStatus,
                    now
            ));
        }

        return saved;
    }

    // Delete
    @Transactional
    public void deleteUser(Long id) {
        UserProfile user = getUserById(id);
        userProfileRepository.delete(user);
        eventPublisher.publishEvent(new UserDomainEvent(
                UserEventType.USER_DELETED,
                user.getId(),
                user.getRole(),
                user.getStatus(),
                null,
                Instant.now()
        ));
    }

    // Search by email
    public UserProfile getUserByEmail(String email) {
        return userProfileRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with email: " + email));
    }

    // Search by Keycloak ID
    public UserProfile getUserByKeycloakId(String keycloakId) {
        return userProfileRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with Keycloak ID: " + keycloakId));
    }
}
