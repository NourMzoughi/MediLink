package com.medilink.eventvolunteer.messaging.event;

public enum DomainEventType {
    HealthEventPublished("health-event.published"),
    HealthEventCancelled("health-event.cancelled"),
    EventRegistrationConfirmed("event-registration.confirmed"),
    EventRegistrationCancelled("event-registration.cancelled"),
    VolunteerApplicationAccepted("volunteer-application.accepted"),
    VolunteerApplicationRejected("volunteer-application.rejected"),
    VolunteerApplicationCancelled("volunteer-application.cancelled");

    private final String topic;

    DomainEventType(String topic) {
        this.topic = topic;
    }

    public String routingKey() {
        return "medilink.event-volunteer." + topic + ".v1";
    }
}
