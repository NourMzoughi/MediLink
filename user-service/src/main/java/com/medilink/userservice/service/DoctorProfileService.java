
package com.medilink.userservice.service;

import com.medilink.userservice.entity.DoctorProfile;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.repository.DoctorProfileRepository;
import com.medilink.userservice.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class DoctorProfileService {

    private final DoctorProfileRepository doctorProfileRepository;

    public DoctorProfileService(DoctorProfileRepository doctorProfileRepository) {
        this.doctorProfileRepository = doctorProfileRepository;
    }

    // Create
    public DoctorProfile createDoctorProfile(DoctorProfile doctor) {
        Long userId = doctor.getUserProfile().getId();
        if (doctorProfileRepository.findByUserProfileId(userId).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Un profil médecin existe déjà pour cet utilisateur"
            );
        }
        if (doctorProfileRepository.existsByLicenseNumber(doctor.getLicenseNumber())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce numéro de licence est déjà utilisé par un autre médecin"
            );
        }
        return doctorProfileRepository.save(doctor);
    }

    // Read all
    public List<DoctorProfile> getAllDoctorProfiles() {
        return doctorProfileRepository.findAll();
    }

    // Read by ID
    public DoctorProfile getDoctorProfileById(Long id) {
        return doctorProfileRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Doctor profile not found with ID: " + id));
    }

    // Read by User ID
    public DoctorProfile getDoctorProfileByUserId(Long userId) {
        return doctorProfileRepository.findByUserProfileId(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Doctor profile not found for user ID: " + userId));
    }

    // Search by specialty
    public List<DoctorProfile> getDoctorsBySpecialty(String specialty) {
        return doctorProfileRepository.findBySpecialtyIgnoreCase(specialty);
    }

    // Update
    public DoctorProfile updateDoctorProfile(Long id, DoctorProfile details) {
        DoctorProfile doctor = getDoctorProfileById(id);

        if (!doctor.getLicenseNumber().equals(details.getLicenseNumber())
                && doctorProfileRepository.existsByLicenseNumber(details.getLicenseNumber())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce numéro de licence est déjà utilisé par un autre médecin"
            );
        }

        doctor.setSpecialty(details.getSpecialty());
        doctor.setLicenseNumber(details.getLicenseNumber());
        doctor.setWorkplace(details.getWorkplace());
        doctor.setConsultationFee(details.getConsultationFee());

        return doctorProfileRepository.save(doctor);
    }

    // Delete
    @Transactional
    public void deleteDoctorProfile(Long id) {
        DoctorProfile doctor = getDoctorProfileById(id);
        UserProfile user = doctor.getUserProfile();
        if (user != null) {
            user.setDoctorProfile(null);
        }
        doctorProfileRepository.delete(doctor);
        doctorProfileRepository.flush();
    }
}
