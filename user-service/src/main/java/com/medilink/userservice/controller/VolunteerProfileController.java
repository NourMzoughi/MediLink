
package com.medilink.userservice.controller;

import com.medilink.userservice.dto.VolunteerProfileRequest;
import com.medilink.userservice.dto.VolunteerProfileResponse;
import com.medilink.userservice.entity.VolunteerProfile;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.service.VolunteerProfileService;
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
        name = "Volunteer Management",
        description = "API for managing volunteer profiles and availability"
)
@RestController
@RequestMapping("/api/volunteers")
public class VolunteerProfileController {

    private final VolunteerProfileService volunteerProfileService;
    private final UserProfileService userProfileService;

    public VolunteerProfileController(VolunteerProfileService volunteerProfileService,
                                      UserProfileService userProfileService) {
        this.volunteerProfileService = volunteerProfileService;
        this.userProfileService = userProfileService;
    }

    @Operation(summary = "Create a new volunteer profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Volunteer profile created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid volunteer profile data"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "Volunteer profile already exists for this user")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTEER')")
    @PostMapping
    public VolunteerProfileResponse createVolunteer(
            @Valid @RequestBody VolunteerProfileRequest request) {

        UserProfile user = userProfileService.getUserById(request.getUserId());

        VolunteerProfile volunteer = new VolunteerProfile();
        volunteer.setUserProfile(user);
        volunteer.setSkills(request.getSkills());
        volunteer.setAvailability(request.getAvailability());
        volunteer.setExperienceLevel(request.getExperienceLevel());

        return toResponse(volunteerProfileService.createVolunteerProfile(volunteer));
    }

    @Operation(summary = "Get all volunteer profiles")
    @ApiResponse(responseCode = "200", description = "List of all volunteer profiles")
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTEER')")
    @GetMapping
    public List<VolunteerProfileResponse> getAllVolunteers() {
        return volunteerProfileService.getAllVolunteerProfiles()
                .stream().map(this::toResponse).toList();
    }

    @Operation(summary = "Get volunteer profile by ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Volunteer profile found"),
            @ApiResponse(responseCode = "404", description = "Volunteer profile not found")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTEER')")
    @GetMapping("/{id}")
    public VolunteerProfileResponse getVolunteerById(@PathVariable Long id) {
        return toResponse(volunteerProfileService.getVolunteerProfileById(id));
    }

    @Operation(summary = "Get volunteer profile by user ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Volunteer profile found"),
            @ApiResponse(responseCode = "404", description = "Volunteer profile not found for this user")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTEER')")
    @GetMapping("/user/{userId}")
    public VolunteerProfileResponse getVolunteerByUserId(@PathVariable Long userId) {
        return toResponse(volunteerProfileService.getVolunteerProfileByUserId(userId));
    }

    @Operation(summary = "Update volunteer profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Volunteer profile updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid volunteer profile data"),
            @ApiResponse(responseCode = "404", description = "Volunteer profile not found")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'VOLUNTEER')")
    @PutMapping("/{id}")
    public VolunteerProfileResponse updateVolunteer(
            @PathVariable Long id,
            @Valid @RequestBody VolunteerProfileRequest request) {

        VolunteerProfile details = new VolunteerProfile();
        details.setSkills(request.getSkills());
        details.setAvailability(request.getAvailability());
        details.setExperienceLevel(request.getExperienceLevel());

        return toResponse(volunteerProfileService.updateVolunteerProfile(id, details));
    }

    @Operation(summary = "Delete volunteer profile")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Volunteer profile deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Volunteer profile not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public String deleteVolunteer(@PathVariable Long id) {
        volunteerProfileService.deleteVolunteerProfile(id);
        return "Volunteer profile deleted successfully";
    }

    private VolunteerProfileResponse toResponse(VolunteerProfile volunteer) {
        return new VolunteerProfileResponse(
                volunteer.getId(),
                volunteer.getUserProfile().getId(),
                volunteer.getSkills(),
                volunteer.getAvailability(),
                volunteer.getExperienceLevel()
        );
    }
}
