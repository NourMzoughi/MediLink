
package com.medilink.userservice.controller;

import com.medilink.userservice.dto.UserProfileRequest;
import com.medilink.userservice.dto.UserProfileResponse;
import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.service.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import java.util.List;

@Tag(
        name = "User Management",
        description = "API for managing user profiles"
)
@RestController
@RequestMapping("/api/users")
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @Operation(summary = "Create a new user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "User created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid user data"),
            @ApiResponse(responseCode = "409", description = "Email or Keycloak ID already exists")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public UserProfileResponse createUser(@Valid @RequestBody UserProfileRequest request) {
        UserProfile user = new UserProfile();
        user.setKeycloakId(request.getKeycloakId());
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setCity(request.getCity());
        user.setRole(request.getRole());
        user.setStatus(request.getStatus());

        UserProfile savedUser = userProfileService.createUser(user);

        return toResponse(savedUser);
    }

    @Operation(summary = "Get current authenticated user profile from Keycloak JWT")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Current user found"),
            @ApiResponse(responseCode = "401", description = "JWT token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "No profile linked to this Keycloak ID")
    })
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me")
    public UserProfileResponse getCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton JWT Keycloak requis");
        }
        return toResponse(userProfileService.getUserByKeycloakId(jwt.getSubject()));
    }

    @Operation(summary = "Get all users")
    @ApiResponse(responseCode = "200", description = "List of all users")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public List<UserProfileResponse> getAllUsers() {
        return userProfileService.getAllUsers()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Operation(summary = "Get user by ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "User found"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @PreAuthorize("hasRole('ADMIN') or @userSecurity.isOwner(#id, authentication)")
    @GetMapping("/{id}")
    public UserProfileResponse getUserById(@PathVariable Long id) {
        return toResponse(userProfileService.getUserById(id));
    }

    @Operation(summary = "Get user by email")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "User found"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/email/{email}")
    public UserProfileResponse getUserByEmail(@PathVariable String email) {
        return toResponse(userProfileService.getUserByEmail(email));
    }

    @Operation(summary = "Update user information")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "User updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid user data"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "Email already in use")
    })
    @PreAuthorize("hasRole('ADMIN') or @userSecurity.isOwner(#id, authentication)")
    @PutMapping("/{id}")
    public UserProfileResponse updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UserProfileRequest request) {

        UserProfile user = new UserProfile();
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setCity(request.getCity());
        user.setRole(request.getRole());
        user.setStatus(request.getStatus());

        return toResponse(userProfileService.updateUser(id, user));
    }

    @Operation(summary = "Delete a user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "User deleted successfully"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public String deleteUser(@PathVariable Long id) {
        userProfileService.deleteUser(id);
        return "User deleted successfully";
    }

    private UserProfileResponse toResponse(UserProfile user) {
        return new UserProfileResponse(
                user.getId(),
                user.getKeycloakId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getCity(),
                user.getRole(),
                user.getStatus()
        );
    }
}
