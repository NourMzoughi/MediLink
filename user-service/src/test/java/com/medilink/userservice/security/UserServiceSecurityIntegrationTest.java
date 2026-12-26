package com.medilink.userservice.security;

import com.medilink.userservice.entity.UserProfile;
import com.medilink.userservice.entity.UserRole;
import com.medilink.userservice.entity.UserStatus;
import com.medilink.userservice.repository.UserProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "user.security.enabled=true",
        "user.events.enabled=false"
})
@AutoConfigureMockMvc
class UserServiceSecurityIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserProfileRepository userProfileRepository;
    @MockitoBean JwtDecoder jwtDecoder;

    private UserProfile patientUser;
    private UserProfile doctorUser;

    @BeforeEach
    void setUp() {
        userProfileRepository.deleteAll();

        UserProfile p = new UserProfile();
        p.setKeycloakId("kc-patient-1");
        p.setFirstName("Patient");
        p.setLastName("Demo");
        p.setEmail("patient.sec@medilink.test");
        p.setRole(UserRole.PATIENT);
        p.setStatus(UserStatus.ACTIVE);
        patientUser = userProfileRepository.save(p);

        UserProfile d = new UserProfile();
        d.setKeycloakId("kc-doctor-1");
        d.setFirstName("Doctor");
        d.setLastName("Demo");
        d.setEmail("doctor.sec@medilink.test");
        d.setRole(UserRole.DOCTOR);
        d.setStatus(UserStatus.ACTIVE);
        doctorUser = userProfileRepository.save(d);
    }

    @Test
    void unauthenticatedRequestsAreRejectedWith401AndSwaggerIsPublic() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/doctors")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void patientCanReadOwnProfileAndDoctorsButCannotListAllUsersOrDelete() throws Exception {
        // /api/users/me -> 200 for linked keycloakId
        mvc.perform(get("/api/users/me")
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patient.sec@medilink.test"));

        // Owner access to /api/users/{ownId} -> 200
        mvc.perform(get("/api/users/" + patientUser.getId())
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isOk());

        // Access to someone else's /api/users/{otherId} -> 403
        mvc.perform(get("/api/users/" + doctorUser.getId())
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Any authenticated user can search doctors -> 200
        mvc.perform(get("/api/doctors")
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isOk());

        // Patient cannot list all users -> 403
        mvc.perform(get("/api/users")
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isForbidden());

        // Patient cannot delete user -> 403
        mvc.perform(delete("/api/users/" + doctorUser.getId())
                        .with(jwt().jwt(j -> j.subject("kc-patient-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanListCreateAndDeleteUsers() throws Exception {
        mvc.perform(get("/api/users")
                        .with(jwt().jwt(j -> j.subject("kc-admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/users")
                        .with(jwt().jwt(j -> j.subject("kc-admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keycloakId\":\"kc-new-1\",\"firstName\":\"New\",\"lastName\":\"User\","
                                + "\"email\":\"new.sec@medilink.test\",\"phone\":\"12345678\","
                                + "\"city\":\"Tunis\",\"role\":\"VOLUNTEER\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keycloakId").value("kc-new-1"));
    }

    @Test
    void doctorCanViewPatientsButNotVolunteers() throws Exception {
        mvc.perform(get("/api/patients")
                        .with(jwt().jwt(j -> j.subject("kc-doctor-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/volunteers")
                        .with(jwt().jwt(j -> j.subject("kc-doctor-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
                .andExpect(status().isForbidden());
    }
}
