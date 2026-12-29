package com.medilink.forum.moderation;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours complet de la modération IA des commentaires, avec la vraie sécurité Spring (jetons Keycloak simulés) :
 * analyse automatique → FLAGGED + avertissement → masqué aux autres → l'administrateur valide ou supprime.
 */
@SpringBootTest(properties = "forum.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommentModerationIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean UserClient userClient;

    long postId;

    static Jwt jwt(String token, String username, String... roles) {
        return Jwt.withTokenValue(token).header("alg", "RS256").subject(username)
                .claim("preferred_username", username).claim("email", username + "@medilink.tn")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
    }

    static String bearer(String token) { return "Bearer " + token; }

    @BeforeEach
    void setUp() throws Exception {
        when(jwtDecoder.decode(anyString())).thenAnswer(inv -> switch ((String) inv.getArgument(0)) {
            case "patient-token" -> jwt("patient-token", "patient", "PATIENT");
            case "patient2-token" -> jwt("patient2-token", "patient2", "PATIENT");
            case "medecin-token" -> jwt("medecin-token", "medecin", "DOCTOR");
            case "admin-token" -> jwt("admin-token", "admin", "ADMIN");
            default -> throw new BadJwtException("jeton invalide");
        });
        when(userClient.currentProfile()).thenAnswer(inv -> {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            return switch (auth.getName()) {
                case "patient" -> new UserSummary(1L, UserSummary.Role.PATIENT, UserSummary.Status.ACTIVE);
                case "patient2" -> new UserSummary(2L, UserSummary.Role.PATIENT, UserSummary.Status.ACTIVE);
                case "medecin" -> new UserSummary(3L, UserSummary.Role.DOCTOR, UserSummary.Status.ACTIVE);
                case "admin" -> new UserSummary(9L, UserSummary.Role.ADMIN, UserSummary.Status.ACTIVE);
                default -> null;
            };
        });
        String cat = mvc.perform(post("/api/forum/categories").header(HttpHeaders.AUTHORIZATION, bearer("admin-token"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Moderation " + UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Tests IA\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String post = mvc.perform(post("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, bearer("medecin-token"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + json.readTree(cat).get("id").asLong()
                                + ",\"authorId\":3,\"title\":\"Bien récupérer après un don\",\"content\":\"Buvez beaucoup d'eau et reposez-vous.\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        postId = json.readTree(post).get("id").asLong();
    }

    private JsonNode comment(String token, long authorId, String text) throws Exception {
        String body = mvc.perform(post("/api/forum/posts/" + postId + "/comments").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("authorId", authorId, "content", text))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private List<Long> visibleIds(String token) throws Exception {
        String body = mvc.perform(get("/api/forum/posts/" + postId + "/comments").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("content").findValues("id").stream().map(JsonNode::asLong).toList();
    }

    @Test
    void respectfulCommentIsPublishedImmediately() throws Exception {
        JsonNode c = comment("patient-token", 1, "Merci docteur, vos conseils m'ont beaucoup aidé.");
        assertThat(c.get("moderationStatus").asText()).isEqualTo("VISIBLE");
        assertThat(c.get("toxicityLevel").asText()).isIn("AUCUNE", "FAIBLE");
        assertThat(c.get("warning").isNull()).isTrue();
        assertThat(visibleIds("patient2-token")).contains(c.get("id").asLong());
    }

    @Test
    void toxicCommentIsFlaggedHiddenThenApprovedByAdmin() throws Exception {
        JsonNode c = comment("patient-token", 1, "T'es un connard, ferme ta gueule");
        long id = c.get("id").asLong();
        assertThat(c.get("moderationStatus").asText()).isEqualTo("FLAGGED");
        assertThat(c.get("toxicityLevel").asText()).isEqualTo("ELEVEE");
        assertThat(c.get("toxicityScore").asInt()).isGreaterThanOrEqualTo(75);
        assertThat(c.get("warning").asText()).contains("signalé automatiquement");

        assertThat(visibleIds("patient2-token")).doesNotContain(id);   // masqué aux autres membres
        assertThat(visibleIds("patient-token")).contains(id);          // l'auteur le voit, avec l'avertissement
        assertThat(visibleIds("admin-token")).contains(id);

        mvc.perform(get("/api/forum/moderation/comments").header(HttpHeaders.AUTHORIZATION, bearer("admin-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].flaggedTerms[0]").value("connard"));

        mvc.perform(patch("/api/forum/moderation/comments/" + id + "/approve").header(HttpHeaders.AUTHORIZATION, bearer("admin-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.moderatedBy").value(9));
        assertThat(visibleIds("patient2-token")).contains(id);
    }

    @Test
    void adminDeletesAFlaggedComment() throws Exception {
        long id = comment("patient-token", 1, "Espèce de cafard répugnant, dégage").get("id").asLong();
        mvc.perform(delete("/api/forum/moderation/comments/" + id).param("reason", "Insulte")
                        .header(HttpHeaders.AUTHORIZATION, bearer("admin-token")))
                .andExpect(status().isNoContent());
        assertThat(visibleIds("admin-token")).doesNotContain(id);
    }

    @Test
    void onlyAdminsAndModeratorsAccessTheModerationQueue() throws Exception {
        mvc.perform(get("/api/forum/moderation/comments").header(HttpHeaders.AUTHORIZATION, bearer("patient-token")))
                .andExpect(status().isForbidden());
        long id = comment("patient-token", 1, "Quelle bande de clowns incapables").get("id").asLong();
        mvc.perform(patch("/api/forum/moderation/comments/" + id + "/approve").header(HttpHeaders.AUTHORIZATION, bearer("patient2-token")))
                .andExpect(status().isForbidden());
    }

    @Test
    void statsAndDetectorToolForTheAdmin() throws Exception {
        comment("patient-token", 1, "Ferme ta gueule imbécile");
        mvc.perform(get("/api/forum/moderation/comments/stats").header(HttpHeaders.AUTHORIZATION, bearer("admin-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flagThreshold").value(50))
                .andExpect(jsonPath("$.model.accuracy").isNumber())
                .andExpect(jsonPath("$.model.validationCroisee").value("5 plis"));
        mvc.perform(post("/api/forum/moderation/toxicity/check").header(HttpHeaders.AUTHORIZATION, bearer("admin-token"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"c0nn4rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flagged").value(true))
                .andExpect(jsonPath("$.terms[0]").value("connard"));
    }

    @Test
    void editingACommentIsAnalysedAgain() throws Exception {
        JsonNode c = comment("patient-token", 1, "Merci pour l'article.");
        long id = c.get("id").asLong();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/forum/comments/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer("patient-token")).header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Finalement t'es qu'un idiot\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("FLAGGED"));
    }
}
