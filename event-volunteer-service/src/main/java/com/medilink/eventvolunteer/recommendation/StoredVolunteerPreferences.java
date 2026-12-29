package com.medilink.eventvolunteer.recommendation;

import jakarta.persistence.*;

@Entity
@Table(name = "volunteer_recommendation_preferences")
public class StoredVolunteerPreferences {
    @Id
    @Column(length = 255)
    private String subject;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String preferencesJson;

    protected StoredVolunteerPreferences() {}

    public StoredVolunteerPreferences(String subject, String preferencesJson) {
        this.subject = subject;
        this.preferencesJson = preferencesJson;
    }

    public String getPreferencesJson() { return preferencesJson; }
}
