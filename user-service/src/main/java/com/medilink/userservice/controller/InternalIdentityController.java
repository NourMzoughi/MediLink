package com.medilink.userservice.controller;

import com.medilink.userservice.repository.UserProfileRepository;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController

public class InternalIdentityController {
    private final UserProfileRepository users;
    public InternalIdentityController(UserProfileRepository users) { this.users = users; }

    @GetMapping("/internal/users/me")
    public Identity me(JwtAuthenticationToken authentication) {
        var user = users.findByKeycloakId(authentication.getToken().getSubject())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Identity(user.getId(), user.getKeycloakId(), user.getRole().name(), user.getStatus().name());
    }

    @GetMapping("/internal/users/{id}")
    public Lookup lookup(@PathVariable Long id, JwtAuthenticationToken authentication) {
        var caller = users.findByKeycloakId(authentication.getToken().getSubject())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        boolean admin = caller.getRole().name().equals("ADMIN")
            && authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!caller.getStatus().name().equals("ACTIVE") || (!admin && !caller.getId().equals(id))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        var target = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Lookup(target.getId(), target.getStatus().name());
    }

    @GetMapping("/internal/directory/{id}")
    public DirectoryEntry directory(@PathVariable Long id) {
        var user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new DirectoryEntry(id, user.getRole().name(), user.getStatus().name(),
                user.getFirstName() + " " + user.getLastName(), user.getEmail(), user.getPhone());
    }

    public record DirectoryEntry(Long id, String role, String status, String fullName, String email, String phone) {}

    public record Lookup(Long id, String status) {}

    public record Identity(Long id, String keycloakId, String role, String status) {}
}
