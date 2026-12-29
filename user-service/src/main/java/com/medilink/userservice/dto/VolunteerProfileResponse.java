
package com.medilink.userservice.dto;

public class VolunteerProfileResponse {

    private Long id;
    private Long userId;
    private String skills;
    private String availability;
    private String experienceLevel;

    public VolunteerProfileResponse(Long id, Long userId, String skills,
                                    String availability, String experienceLevel) {
        this.id = id;
        this.userId = userId;
        this.skills = skills;
        this.availability = availability;
        this.experienceLevel = experienceLevel;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getSkills() {
        return skills;
    }

    public String getAvailability() {
        return availability;
    }

    public String getExperienceLevel() {
        return experienceLevel;
    }
}
