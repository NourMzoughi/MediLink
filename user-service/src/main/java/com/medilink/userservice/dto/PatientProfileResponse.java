
package com.medilink.userservice.dto;

import java.time.LocalDate;

public class PatientProfileResponse {

    private Long id;
    private Long userId;
    private LocalDate dateOfBirth;
    private String gender;
    private String emergencyContact;

    public PatientProfileResponse(Long id, Long userId,
                                  LocalDate dateOfBirth,
                                  String gender,
                                  String emergencyContact) {
        this.id = id;
        this.userId = userId;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.emergencyContact = emergencyContact;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getGender() {
        return gender;
    }

    public String getEmergencyContact() {
        return emergencyContact;
    }
}
