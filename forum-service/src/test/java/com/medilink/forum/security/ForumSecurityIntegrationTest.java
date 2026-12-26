package com.medilink.forum.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.client.UserClient;
import com.medilink.forum.dto.UserSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Étape 11 : sécurité JWT du forum, avec le vrai filtre Spring Security et la vraie conversion des rôles
 * Keycloak (seul le décodage du jeton est simulé : "patient-token", "moderateur-token"…).
 */
@SpringBootTest(properties = "forum.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForumSecurityIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean UserClient userClient;

    long categoryId;

    static Jwt jwt(String token, String username, String email, String... roles) {
        return Jwt.withTokenValue(token).header("alg", "RS256").subject(username)
                .claim("preferred_username", username).claim("email", email)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }

    @BeforeEach
    void setUp() throws Exception {
        when(jwtDecoder.decode(anyString())).thenAnswer(inv -> switch ((String) inv.getArgument(0)) {
            case "patient-token" -> jwt("patient-token", "patient", "patient@medilink.tn", "PATIENT");
            case "moderateur-token" -> jwt("moderateur-token", "moderateur", "moderateur@medilink.tn", "MODERATOR");
            case "medecin-token" -> jwt("medecin-token", "medecin", "medecin@medilink.tn", "DOCTOR");
            case "sans-profil-token" -> jwt("sans-profil-token", "inconnu", "inconnu@medilink.tn", "DOCTOR");
            default -> throw new BadJwtException("jeton invalide");
        });
        when(userClient.currentProfile()).thenAnswer(inv -> {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            return switch (auth.getName()) {
                case "patient" -> new UserSummary(1L, UserSummary.Role.PATIENT, UserSummary.Status.ACTIVE);
                case "medecin" -> new UserSummary(3L, UserSummary.Role.DOCTOR, UserSummary.Status.ACTIVE);
                default -> null;
            };
        });

        String body = mvc.perform(post("/api/forum/categories").header(HttpHeaders.AUTHORIZATION, bearer("moderateur-token"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Securite " + UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Tests JWT\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        categoryId = json.readTree(body).get("id").asLong();
    }

    private String postBody(long authorId) {
        return "{\"categoryId\":" + categoryId + ",\"authorId\":" + authorId
                + ",\"title\":\"Question securisee\",\"content\":\"Contenu de test avec jeton Keycloak.\"}";
    }

    @Test
    void readingTheForumRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/forum/categories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/forum/posts")).andExpect(status().isUnauthorized());
    }

    @Test
    void writingWithoutTokenIsRejected() throws Exception {
        mvc.perform(post("/api/forum/posts").contentType(MediaType.APPLICATION_JSON).content(postBody(1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("faux"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void doctorPublishesInHisOwnName() throws Exception {
        mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("medecin-token"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorId").value(3));
    }

    @Test
    void doctorCannotPublishForSomeoneElse() throws Exception {
        mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("medecin-token"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("#3")));
    }

    @Test
    void patientCannotCreateADiscussionButCanReply() throws Exception {
        mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("patient-token"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(1)))
                .andExpect(status().isForbidden());

        String created = mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("medecin-token"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(3)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long postId = json.readTree(created).get("id").asLong();

        mvc.perform(post("/api/forum/posts/" + postId + "/comments").header(HttpHeaders.AUTHORIZATION, bearer("patient-token"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authorId\":1,\"content\":\"Merci docteur, c'est tres clair.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorId").value(1));
    }

    @Test
    void tokenWithoutUserServiceProfileIsRejected() throws Exception {
        mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("sans-profil-token"))
                        .contentType(MediaType.APPLICATION_JSON).content(postBody(1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void moderationIsReservedToModerators() throws Exception {
        mvc.perform(get("/api/forum/moderation/reports").header(HttpHeaders.AUTHORIZATION, bearer("patient-token")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/forum/moderation/reports").header(HttpHeaders.AUTHORIZATION, bearer("moderateur-token")))
                .andExpect(status().isOk());
    }

    @Test
    void onlyStaffManagesCategories() throws Exception {
        mvc.perform(post("/api/forum/categories").header(HttpHeaders.AUTHORIZATION, bearer("patient-token"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Interdit\",\"description\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void notificationsRequireTheOwnersToken() throws Exception {
        mvc.perform(get("/api/forum/notifications").param("userId", "1"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/forum/notifications").param("userId", "1").header(HttpHeaders.AUTHORIZATION, bearer("patient-token")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/forum/notifications").param("userId", "2").header(HttpHeaders.AUTHORIZATION, bearer("patient-token")))
                .andExpect(status().isForbidden());
    }
}
