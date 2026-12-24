package com.medilink.forum.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sans clé d'API IA (profil de test) : erreur 503 explicite, jamais de faux texte. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForumAiControllerTest {

    @Autowired MockMvc mvc;

    @Test
    void withoutAiKeyTheDraftEndpointExplainsWhatIsMissing() throws Exception {
        mvc.perform(post("/api/forum/ai/draft").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keywords\":\"Bien récupérer après un don de sang\",\"kind\":\"CONSEIL\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("clé d'API IA")));
        mvc.perform(get("/api/forum/ai/status")).andExpect(status().isOk()).andExpect(jsonPath("$.engine").value("aucune"));
    }

    @Test
    void emptyTitleIsRejected() throws Exception {
        mvc.perform(post("/api/forum/ai/draft").contentType(MediaType.APPLICATION_JSON).content("{\"keywords\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
