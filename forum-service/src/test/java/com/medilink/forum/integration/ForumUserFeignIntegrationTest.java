package com.medilink.forum.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Étape 10 : test d'intégration de la communication SYNCHRONE.
 * Le vrai client OpenFeign du forum appelle un vrai serveur HTTP qui imite user-service
 * (statuts ACTIVE / INACTIVE, 404), puis ce serveur est arrêté pour vérifier le 503.
 */
@SpringBootTest(properties = "forum.clients.user-service.validation-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForumUserFeignIntegrationTest {

    static final List<String> calls = new CopyOnWriteArrayList<>();
    static HttpServer fakeUserService;

    @DynamicPropertySource
    static void userServiceUrl(DynamicPropertyRegistry registry) throws IOException {
        fakeUserService = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fakeUserService.createContext("/api/users/", exchange -> {
            try (exchange) {
                String id = exchange.getRequestURI().getPath().substring("/api/users/".length());
                calls.add(id);
                String body = switch (id) {
                    case "1" -> "{\"id\":1,\"firstName\":\"Amira\",\"role\":\"PATIENT\",\"status\":\"ACTIVE\"}";
                    case "3" -> "{\"id\":3,\"firstName\":\"Ines\",\"role\":\"PATIENT\",\"status\":\"INACTIVE\"}";
                    default -> null;
                };
                byte[] payload = (body == null ? "{\"message\":\"introuvable\"}" : body).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(body == null ? 404 : 200, payload.length);
                exchange.getResponseBody().write(payload);
            }
        });
        fakeUserService.start();
        registry.add("forum.clients.user-service.url",
                () -> "http://127.0.0.1:" + fakeUserService.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        if (fakeUserService != null) fakeUserService.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String postBody(long categoryId, long authorId) {
        return "{\"categoryId\":" + categoryId + ",\"authorId\":" + authorId
                + ",\"title\":\"Appel synchrone\",\"content\":\"Le forum doit verifier l'auteur dans user-service.\"}";
    }

    @Test
    void forumWaitsForUserServiceBeforePublishing() throws Exception {
        String cat = mvc.perform(post("/api/forum/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Feign " + UUID.randomUUID().toString().substring(0, 8) + "\",\"description\":\"Tests\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long categoryId = json.readTree(cat).get("id").asLong();

        // ACTIVE -> 201
        mvc.perform(post("/api/forum/posts").contentType(MediaType.APPLICATION_JSON).content(postBody(categoryId, 1)))
                .andExpect(status().isCreated());
        // INACTIVE -> 400
        mvc.perform(post("/api/forum/posts").contentType(MediaType.APPLICATION_JSON).content(postBody(categoryId, 3)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Utilisateur 3 inactif : action impossible"));
        // 404 dans user-service -> 400
        mvc.perform(post("/api/forum/posts").contentType(MediaType.APPLICATION_JSON).content(postBody(categoryId, 99)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("inexistant")));
        assertThat(calls).contains("1", "3", "99");

        // user-service en panne -> 503
        fakeUserService.stop(0);
        mvc.perform(post("/api/forum/posts").contentType(MediaType.APPLICATION_JSON).content(postBody(categoryId, 1)))
                .andExpect(status().isServiceUnavailable());
    }
}
