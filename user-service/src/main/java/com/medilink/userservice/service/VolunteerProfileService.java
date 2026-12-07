
package com.medilink.userservice.service;

import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.entity.VolunteerProfile;
import com.medilink.userservice.repository.VolunteerProfileRepository;
import com.medilink.userservice.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class VolunteerProfileService {

    private final VolunteerProfileRepository volunteerProfileRepository;

    public VolunteerProfileService(VolunteerProfileRepository volunteerProfileRepository) {
        this.volunteerProfileRepository = volunteerProfileRepository;
    }

    // Create
    public VolunteerProfile createVolunteerProfile(VolunteerProfile volunteer) {
        Long userId = volunteer.getUserProfile().getId();
        if (volunteerProfileRepository.findByUserProfileId(userId).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Un profil bénévole existe déjà pour cet utilisateur"
            );
        }
        return volunteerProfileRepository.save(volunteer);
    }

    // Read all
    public List<VolunteerProfile> getAllVolunteerProfiles() {
        return volunteerProfileRepository.findAll();
    }

    // Read by ID
    public VolunteerProfile getVolunteerProfileById(Long id) {
        return volunteerProfileRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Volunteer profile not found with ID: " + id));
    }

    // Read by User ID
    public VolunteerProfile getVolunteerProfileByUserId(Long userId) {
        return volunteerProfileRepository.findByUserProfileId(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Volunteer profile not found for user ID: " + userId));
    }

    // Update
    public VolunteerProfile updateVolunteerProfile(Long id, VolunteerProfile details) {
        VolunteerProfile volunteer = getVolunteerProfileById(id);

        volunteer.setSkills(details.getSkills());
        volunteer.setAvailability(details.getAvailability());
        volunteer.setExperienceLevel(details.getExperienceLevel());

        return volunteerProfileRepository.save(volunteer);
    }

    // Delete
    @Transactional
    public void deleteVolunteerProfile(Long id) {
        VolunteerProfile volunteer = getVolunteerProfileById(id);
        UserProfile user = volunteer.getUserProfile();
        if (user != null) {
            user.setVolunteerProfile(null);
        }
        volunteerProfileRepository.delete(volunteer);
        volunteerProfileRepository.flush();
    }
}
