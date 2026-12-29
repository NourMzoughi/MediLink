package com.medilink.eventvolunteer.config;

import com.medilink.eventvolunteer.client.*;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.service.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;
import com.medilink.eventvolunteer.exception.UserDirectoryException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import org.springframework.http.HttpStatus;
import java.util.Objects;

@Component("identity")
@RequestScope
public class Identity {
    private final UserClient client;
    private final HealthEventService events;
    private final EventRegistrationService registrations;
    private final VolunteerApplicationService applications;
    private IdentitySummary profile;

    public Identity(UserClient client, HealthEventService events, EventRegistrationService registrations,
                    VolunteerApplicationService applications) {
        this.client = client;
        this.events = events;
        this.registrations = registrations;
        this.applications = applications;
    }

    private JwtAuthenticationToken jwt() {
        return (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
    }

    public boolean active() {
        if (profile == null) {
            try {
                profile = client.me();
            } catch (feign.codec.DecodeException ex) {
                throw new UserDirectoryException(HttpStatus.BAD_GATEWAY, "USER_SERVICE_INVALID_RESPONSE", "Invalid User response");
            } catch (feign.FeignException ex) {
                if (ex.status() == 401 || ex.status() == 403 || ex.status() == 404) return false;
                for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                    if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
                        throw new UserDirectoryException(HttpStatus.GATEWAY_TIMEOUT, "USER_SERVICE_TIMEOUT", "User service timeout");
                    }
                }
                if (ex.status() == 408 || ex.status() == 504) {
                    throw new UserDirectoryException(HttpStatus.GATEWAY_TIMEOUT, "USER_SERVICE_TIMEOUT", "User service timeout");
                }
                if (ex.status() == -1 || ex.status() == 429 || ex.status() >= 500) {
                    throw new UserDirectoryException(HttpStatus.SERVICE_UNAVAILABLE, "USER_SERVICE_UNAVAILABLE", "User service unavailable");
                }
                throw new UserDirectoryException(HttpStatus.BAD_GATEWAY, "USER_SERVICE_INVALID_RESPONSE", "Invalid User response");
            }
        }
        return profile != null && profile.id() != null && Objects.equals(profile.keycloakId(), jwt().getToken().getSubject())
            && profile.status() == UserSummary.Status.ACTIVE && profile.role() != null && hasRole(profile.role())
            && java.util.stream.Stream.of("ADMIN","PATIENT","DOCTOR","VOLUNTEER").filter(this::hasRole).count() == 1;
    }

    private boolean hasRole(String role) {
        return jwt().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }

    private boolean admin() { return hasRole("ADMIN") && "ADMIN".equals(profile.role()); }

    public boolean isAdmin() { return active() && admin(); }
    public long userId() {
        if (!active()) throw new org.springframework.security.access.AccessDeniedException("Inactive profile");
        return profile.id();
    }

    public boolean owns(Long id) { return active() && (admin() || Objects.equals(profile.id(), id)); }
    public boolean ownsOrganizer(Long id) { return owns(id); }
    public boolean visible(EventStatus status) { return active() && (admin() || status == EventStatus.PUBLISHED); }
    public boolean missionVisible(Long eventId) { return visible(events.findById(eventId).getStatus()); }
    public boolean registrationOwner(Long id) { return active() && (admin() || owns(registrations.findById(id).getUserId())); }
    public boolean applicationOwner(Long id) { return active() && (admin() || owns(applications.findById(id).getUserId())); }
}
