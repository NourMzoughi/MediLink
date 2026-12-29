
package com.medilink.userservice.service;

import com.medilink.userservice.entity.PatientProfile;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.repository.PatientProfileRepository;
import com.medilink.userservice.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class PatientProfileService {

    private final PatientProfileRepository patientProfileRepository;

    public PatientProfileService(PatientProfileRepository patientProfileRepository) {
        this.patientProfileRepository = patientProfileRepository;
    }

    // Create
    public PatientProfile createPatientProfile(PatientProfile patient) {
        Long userId = patient.getUserProfile().getId();
        if (patientProfileRepository.findByUserProfileId(userId).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Un profil patient existe déjà pour cet utilisateur"
            );
        }
        return patientProfileRepository.save(patient);
    }

    // Read all
    public List<PatientProfile> getAllPatientProfiles() {
        return patientProfileRepository.findAll();
    }

    // Read by ID
    public PatientProfile getPatientProfileById(Long id) {
        return patientProfileRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Patient profile not found with ID: " + id));
    }

    // Read by User ID
    public PatientProfile getPatientProfileByUserId(Long userId) {
        return patientProfileRepository.findByUserProfileId(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Patient profile not found for user ID: " + userId));
    }

    // Update
    public PatientProfile updatePatientProfile(Long id, PatientProfile details) {
        PatientProfile patient = getPatientProfileById(id);

        patient.setDateOfBirth(details.getDateOfBirth());
        patient.setGender(details.getGender());
        patient.setEmergencyContact(details.getEmergencyContact());

        return patientProfileRepository.save(patient);
    }

    // Delete
    @Transactional
    public void deletePatientProfile(Long id) {
        PatientProfile patient = getPatientProfileById(id);
        UserProfile user = patient.getUserProfile();
        if (user != null) {
            user.setPatientProfile(null);
        }
        patientProfileRepository.delete(patient);
        patientProfileRepository.flush();
    }
}
