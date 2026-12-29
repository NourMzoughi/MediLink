package com.medilink.forum;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Scénario complet sur base H2 : catégorie -> post -> commentaire -> recherche -> signalements -> masquage. */
@SpringBootTest(properties = {"spring.cloud.config.enabled=false", "spring.config.import="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForumApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;

    @Test
    void settingsShowLocalConfigurationWhenConfigServerIsDisabled() throws Exception {
        mvc.perform(get("/api/forum/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configSource").value("local"))
                .andExpect(jsonPath("$.autoHideThreshold").value(3))
                .andExpect(jsonPath("$.eventsExchange").value("medilink.events"));
    }

    @Test
    void fullForumScenario() throws Exception {
        long categoryId = idOf(mvc.perform(post("/api/forum/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cardiologie\",\"description\":\"Coeur et tension\"}"))
                .andExpect(status().isCreated())
                .andReturn());

        // nom en double -> 409
        mvc.perform(post("/api/forum/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"cardiologie\"}"))
                .andExpect(status().isConflict());

        long postId = idOf(mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":10,"
                                + "\"title\":\"Tension élevée le matin\","
                                + "\"content\":\"Ma tension est souvent élevée au réveil, est-ce normal ?\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andReturn());

        // validation -> 400
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":10,\"title\":\"abc\",\"content\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").exists());

        // modification par un autre utilisateur -> 403
        mvc.perform(put("/api/forum/posts/" + postId)
                        .header("X-User-Id", 99)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Titre piraté\",\"content\":\"Contenu modifié par un autre\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/forum/posts/" + postId + "/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authorId\":11,\"content\":\"Parlez-en à votre médecin.\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/forum/posts").param("q", "tension"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].commentCount").value(1));

        // signaler son propre post -> 400
        report(postId, 10).andExpect(status().isBadRequest());

        // 3 signalements -> masquage automatique
        report(postId, 20).andExpect(status().isCreated());
        report(postId, 20).andExpect(status().isConflict());
        report(postId, 21).andExpect(status().isCreated());
        report(postId, 22).andExpect(status().isCreated());

        mvc.perform(get("/api/forum/posts/" + postId)).andExpect(status().isNotFound());

        mvc.perform(get("/api/forum/moderation/reports").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        // le modérateur réaffiche la publication
        mvc.perform(patch("/api/forum/moderation/posts/" + postId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PUBLISHED\",\"reason\":\"Signalements non fondés\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // catégorie non vide -> suppression refusée
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/forum/categories/" + categoryId))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.ResultActions report(long postId, long reporterId) throws Exception {
        return mvc.perform(post("/api/forum/posts/" + postId + "/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reporterId\":" + reporterId + ",\"reason\":\"Information médicale douteuse\"}"));
    }

    private long idOf(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asLong();
    }
}
