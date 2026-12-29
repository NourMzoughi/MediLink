
package com.medilink.userservice.controller;

import com.medilink.userservice.dto.DoctorProfileRequest;
import com.medilink.userservice.dto.DoctorProfileResponse;
import com.medilink.userservice.entity.DoctorProfile;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.service.DoctorProfileService;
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
        name = "Doctor Management",
        description = "API for managing doctor profiles and searching doctors by specialty"
)
@RestController
@RequestMapping("/api/doctors")
public class DoctorProfileController {

    private final DoctorProfileService doctorProfileService;
    private final UserProfileService userProfileService;

    public DoctorProfileController(DoctorProfileService doctorProfileService,
                                   UserProfileService userProfileService) {
        this.doctorProfileService = doctorProfileService;
        this.userProfileService = userProfileService;
    }

    @Operation(summary = "Create a new doctor profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Doctor profile created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid doctor profile data"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "Doctor profile or license number already exists")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @PostMapping
    public DoctorProfileResponse createDoctor(@Valid @RequestBody DoctorProfileRequest request) {
        UserProfile user = userProfileService.getUserById(request.getUserId());

        DoctorProfile doctor = new DoctorProfile();
        doctor.setUserProfile(user);
        doctor.setSpecialty(request.getSpecialty());
        doctor.setLicenseNumber(request.getLicenseNumber());
        doctor.setWorkplace(request.getWorkplace());
        doctor.setConsultationFee(request.getConsultationFee());

        return toResponse(doctorProfileService.createDoctorProfile(doctor));
    }

    @Operation(summary = "Get all doctor profiles")
    @ApiResponse(responseCode = "200", description = "List of all doctor profiles")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public List<DoctorProfileResponse> getAllDoctors() {
        return doctorProfileService.getAllDoctorProfiles()
                .stream().map(this::toResponse).toList();
    }

    @Operation(summary = "Get doctor profile by ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Doctor profile found"),
            @ApiResponse(responseCode = "404", description = "Doctor profile not found")
    })
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public DoctorProfileResponse getDoctorById(@PathVariable Long id) {
        return toResponse(doctorProfileService.getDoctorProfileById(id));
    }

    @Operation(summary = "Get doctor profile by user ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Doctor profile found"),
            @ApiResponse(responseCode = "404", description = "Doctor profile not found for this user")
    })
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/user/{userId}")
    public DoctorProfileResponse getDoctorByUserId(@PathVariable Long userId) {
        return toResponse(doctorProfileService.getDoctorProfileByUserId(userId));
    }

    @Operation(summary = "Search doctors by specialty")
    @ApiResponse(responseCode = "200", description = "List of matching doctor profiles")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/specialty/{specialty}")
    public List<DoctorProfileResponse> getDoctorsBySpecialty(@PathVariable String specialty) {
        return doctorProfileService.getDoctorsBySpecialty(specialty)
                .stream().map(this::toResponse).toList();
    }

    @Operation(summary = "Update doctor profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Doctor profile updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid doctor profile data"),
            @ApiResponse(responseCode = "404", description = "Doctor profile not found"),
            @ApiResponse(responseCode = "409", description = "License number already in use")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @PutMapping("/{id}")
    public DoctorProfileResponse updateDoctor(@PathVariable Long id,
                                              @Valid @RequestBody DoctorProfileRequest request) {
        DoctorProfile details = new DoctorProfile();
        details.setSpecialty(request.getSpecialty());
        details.setLicenseNumber(request.getLicenseNumber());
        details.setWorkplace(request.getWorkplace());
        details.setConsultationFee(request.getConsultationFee());

        return toResponse(doctorProfileService.updateDoctorProfile(id, details));
    }

    @Operation(summary = "Delete doctor profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Doctor profile deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Doctor profile not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public String deleteDoctor(@PathVariable Long id) {
        doctorProfileService.deleteDoctorProfile(id);
        return "Doctor profile deleted successfully";
    }

    private DoctorProfileResponse toResponse(DoctorProfile doctor) {
        return new DoctorProfileResponse(
                doctor.getId(),
                doctor.getUserProfile().getId(),
                doctor.getSpecialty(),
                doctor.getLicenseNumber(),
                doctor.getWorkplace(),
                doctor.getConsultationFee()
        );
    }
}
