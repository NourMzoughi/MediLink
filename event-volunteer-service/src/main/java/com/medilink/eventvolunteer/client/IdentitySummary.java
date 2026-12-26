package com.medilink.eventvolunteer.client;

public record IdentitySummary(Long id, String keycloakId, String role, UserSummary.Status status) {}
