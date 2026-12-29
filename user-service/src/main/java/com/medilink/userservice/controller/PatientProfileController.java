
package com.medilink.userservice.controller;

import com.medilink.userservice.dto.PatientProfileRequest;
import com.medilink.userservice.dto.PatientProfileResponse;
import com.medilink.userservice.entity.PatientProfile;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.service.PatientProfileService;
import com.medilink.userservice.service.UserProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(
        name = "Patient Management",
        description = "API for managing patient profiles"
)
@RestController
@RequestMapping("/api/patients")
public class PatientProfileController {

    private final PatientProfileService patientProfileService;
    private final UserProfileService userProfileService;

    public PatientProfileController(
            PatientProfileService patientProfileService,
            UserProfileService userProfileService) {
        this.patientProfileService = patientProfileService;
        this.userProfileService = userProfileService;
    }

    @Operation(summary = "Create a new patient profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Patient profile created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid patient profile data"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "Patient profile already exists for this user")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    @PostMapping
    public PatientProfileResponse createPatient(
            @Valid @RequestBody PatientProfileRequest request) {

        UserProfile user = userProfileService.getUserById(request.getUserId());

        PatientProfile patient = new PatientProfile();
        patient.setUserProfile(user);
        patient.setDateOfBirth(request.getDateOfBirth());
        patient.setGender(request.getGender());
        patient.setEmergencyContact(request.getEmergencyContact());

        return toResponse(patientProfileService.createPatientProfile(patient));
    }

    @Operation(summary = "Get all patient profiles")
    @ApiResponse(responseCode = "200", description = "List of all patient profiles")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @GetMapping
    public List<PatientProfileResponse> getAllPatients() {
        return patientProfileService.getAllPatientProfiles()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Operation(summary = "Get patient profile by ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Patient profile found"),
            @ApiResponse(responseCode = "404", description = "Patient profile not found")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @GetMapping("/{id}")
    public PatientProfileResponse getPatientById(@PathVariable Long id) {
        return toResponse(patientProfileService.getPatientProfileById(id));
    }

    @Operation(summary = "Get patient profile by user ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Patient profile found"),
            @ApiResponse(responseCode = "404", description = "Patient profile not found for this user")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @GetMapping("/user/{userId}")
    public PatientProfileResponse getPatientByUserId(@PathVariable Long userId) {
        return toResponse(patientProfileService.getPatientProfileByUserId(userId));
    }

    @Operation(summary = "Update patient profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Patient profile updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid patient profile data"),
            @ApiResponse(responseCode = "404", description = "Patient profile not found")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    @PutMapping("/{id}")
    public PatientProfileResponse updatePatient(
            @PathVariable Long id,
            @Valid @RequestBody PatientProfileRequest request) {

        PatientProfile details = new PatientProfile();
        details.setDateOfBirth(request.getDateOfBirth());
        details.setGender(request.getGender());
        details.setEmergencyContact(request.getEmergencyContact());

        return toResponse(
                patientProfileService.updatePatientProfile(id, details)
        );
    }

    @Operation(summary = "Delete patient profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Patient profile deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Patient profile not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public String deletePatient(@PathVariable Long id) {
        patientProfileService.deletePatientProfile(id);
        return "Patient profile deleted successfully";
    }

    private PatientProfileResponse toResponse(PatientProfile patient) {
        return new PatientProfileResponse(
                patient.getId(),
                patient.getUserProfile().getId(),
                patient.getDateOfBirth(),
                patient.getGender(),
                patient.getEmergencyContact()
        );
    }
}
