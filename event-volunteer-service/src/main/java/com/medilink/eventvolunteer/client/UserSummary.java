package com.medilink.eventvolunteer.client;

public record UserSummary(Long id, Status status) {
    public enum Status { ACTIVE, INACTIVE, SUSPENDED }
}
