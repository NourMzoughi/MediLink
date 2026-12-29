package com.medilink.userservice.dto;

import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;

public class UserProfileResponse {

    private Long id;
    private String keycloakId;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private String city;
    private UserRole role;
    private UserStatus status;

    public UserProfileResponse(Long id, String keycloakId,
                               String firstName, String lastName,
                               String email, String phone, String city,
                               UserRole role, UserStatus status) {
        this.id = id;
        this.keycloakId = keycloakId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
        this.city = city;
        this.role = role;
        this.status = status;
    }

    public Long getId() { return id; }
    public String getKeycloakId() { return keycloakId; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getCity() { return city; }
    public UserRole getRole() { return role; }
    public UserStatus getStatus() { return status; }
}
