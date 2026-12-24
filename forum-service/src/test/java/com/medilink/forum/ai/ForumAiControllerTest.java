package com.medilink.forum.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForumAiControllerTest {

    @Autowired MockMvc mvc;

    @Test
    void draftEndpointReturnsTitleAndContent() throws Exception {
        mvc.perform(post("/api/forum/ai/draft").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keywords\":\"stress examens sommeil\",\"kind\":\"QUESTION\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("modele-local"))
                .andExpect(jsonPath("$.title").value(containsString("Stress examens sommeil")))
                .andExpect(jsonPath("$.content").value(containsString("Ma question")));
    }

    @Test
    void emptyKeywordsAreRejected() throws Exception {
        mvc.perform(post("/api/forum/ai/draft").contentType(MediaType.APPLICATION_JSON).content("{\"keywords\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
