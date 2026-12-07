
package com.medilink.userservice.service;

import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.repository.UserProfileRepository;
import com.medilink.userservice.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;

    public UserProfileService(UserProfileRepository userProfileRepository) {
        this.userProfileRepository = userProfileRepository;
    }

    // Create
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

        return userProfileRepository.save(user);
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
    public UserProfile updateUser(Long id, UserProfile userDetails) {
        UserProfile user = getUserById(id);

        if (!user.getEmail().equals(userDetails.getEmail())
                && userProfileRepository.existsByEmail(userDetails.getEmail())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cet email est déjà utilisé par un autre utilisateur"
            );
        }

        user.setFirstName(userDetails.getFirstName());
        user.setLastName(userDetails.getLastName());
        user.setEmail(userDetails.getEmail());
        user.setPhone(userDetails.getPhone());
        user.setCity(userDetails.getCity());
        user.setRole(userDetails.getRole());
        user.setStatus(userDetails.getStatus());

        return userProfileRepository.save(user);
    }

    // Delete
    public void deleteUser(Long id) {
        UserProfile user = getUserById(id);
        userProfileRepository.delete(user);
    }

    // Search by email
    public UserProfile getUserByEmail(String email) {
        return userProfileRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with email: " + email));
    }
}
