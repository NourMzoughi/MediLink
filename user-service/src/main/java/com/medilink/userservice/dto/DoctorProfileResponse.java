
package com.medilink.userservice.dto;

public class DoctorProfileResponse {

    private Long id;
    private Long userId;
    private String specialty;
    private String licenseNumber;
    private String workplace;
    private Double consultationFee;

    public DoctorProfileResponse(Long id, Long userId, String specialty,
                                 String licenseNumber, String workplace,
                                 Double consultationFee) {
        this.id = id;
        this.userId = userId;
        this.specialty = specialty;
        this.licenseNumber = licenseNumber;
        this.workplace = workplace;
        this.consultationFee = consultationFee;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getSpecialty() {
        return specialty;
    }

    public String getLicenseNumber() {
        return licenseNumber;
    }

    public String getWorkplace() {
        return workplace;
    }

    public Double getConsultationFee() {
        return consultationFee;
    }
}
