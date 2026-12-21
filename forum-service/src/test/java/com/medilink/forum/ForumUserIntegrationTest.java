package com.medilink.forum;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests d'intégration HTTP réels de OpenFeign + DemoFeignConfig (X-Correlation-Id)
 * contre un serveur HTTP simulé exposant GET /api/users/{id}.
 */
@SpringBootTest(properties = {"spring.cloud.config.enabled=false", "spring.config.import="})
@AutoConfigureMockMvc
@ActiveProfiles({"test", "user-demo"})
class ForumUserIntegrationTest {

    private static final ExecutorService handlers = Executors.newCachedThreadPool();
    private static HttpServer userStubServer;
    private static final List<String> receivedCorrelationIds = new CopyOnWriteArrayList<>();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;

    private long categoryId;

    @DynamicPropertySource
    static void registerUserServiceUrl(DynamicPropertyRegistry registry) throws IOException {
        if (userStubServer == null) {
            userStubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            userStubServer.createContext("/api/users/", exchange -> {
                String correlation = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
                if (correlation != null) {
                    receivedCorrelationIds.add(correlation);
                }
                String path = exchange.getRequestURI().getPath();
                String idPart = path.substring("/api/users/".length());
                int statusCode = 200;
                String body;
                switch (idPart) {
                    case "1" -> body = "{\"id\":1,\"role\":\"VOLUNTEER\",\"status\":\"ACTIVE\"}";
                    case "4" -> body = "{\"id\":4,\"role\":\"PATIENT\",\"status\":\"INACTIVE\"}";
                    case "5" -> body = "{\"id\":5,\"role\":\"DOCTOR\",\"status\":\"SUSPENDED\"}";
                    case "6" -> body = "{\"id\":6,\"role\":\"PATIENT\"}";
                    case "7" -> body = "{\"id\":7,\"role\":\"PATIENT\",\"status\":\"UNKNOWN_STATUS\"}";
                    case "8" -> {
                        try {
                            Thread.sleep(1500);
                        } catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                        }
                        body = "{\"id\":8,\"role\":\"PATIENT\",\"status\":\"ACTIVE\"}";
                    }
                    case "503" -> {
                        statusCode = 503;
                        body = "{\"error\":\"unavailable\"}";
                    }
                    default -> {
                        statusCode = 404;
                        body = "{\"status\":404,\"message\":\"User not found\"}";
                    }
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(statusCode, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            userStubServer.setExecutor(handlers);
            userStubServer.start();
        }
        registry.add("forum.clients.user-service.validation-enabled", () -> "true");
        registry.add("forum.clients.user-service.url",
                () -> "http://127.0.0.1:" + userStubServer.getAddress().getPort());
        registry.add("spring.cloud.openfeign.client.config.user-service.connect-timeout", () -> "500");
        registry.add("spring.cloud.openfeign.client.config.user-service.read-timeout", () -> "500");
    }

    @AfterAll
    static void stopServer() {
        if (userStubServer != null) {
            userStubServer.stop(0);
            handlers.shutdownNow();
            userStubServer = null;
        }
    }

    @BeforeEach
    void setupCategory() throws Exception {
        receivedCorrelationIds.clear();
        MvcResult res = mvc.perform(post("/api/forum/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cat-" + System.nanoTime() + "\",\"description\":\"Test\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        categoryId = json.get("id").asLong();
    }

    @Test
    void activeUserCreatesPostWithCorrelationId() throws Exception {
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":1,"
                                + "\"title\":\"Publication valide\",\"content\":\"Contenu complet pour le test.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorId").value(1));

        assertThat(receivedCorrelationIds).hasSize(1);
        assertThat(receivedCorrelationIds.get(0)).matches("[0-9a-f-]{36}");
    }

    @Test
    void inactiveSuspendedAndMissingUsersAreRejected() throws Exception {
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":4,"
                                + "\"title\":\"Publication refusée\",\"content\":\"Utilisateur inactif.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Utilisateur 4 inactif : action impossible"));

        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":5,"
                                + "\"title\":\"Publication refusée\",\"content\":\"Utilisateur suspendu.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Utilisateur 5 suspendu : action impossible"));

        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":9999,"
                                + "\"title\":\"Publication refusée\",\"content\":\"Utilisateur inexistant.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Utilisateur 9999 inexistant dans user-service"));
    }

    @Test
    void invalidPayloadsTimeoutsAndUpstream503ReturnProperHttpErrors() throws Exception {
        // Missing status -> 502
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":6,"
                                + "\"title\":\"Réponse incomplète\",\"content\":\"Statut manquant.\"}"))
                .andExpect(status().isBadGateway());

        // Unknown status enum -> DecodeException -> 502
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":7,"
                                + "\"title\":\"Statut inconnu\",\"content\":\"Enum invalide.\"}"))
                .andExpect(status().isBadGateway());

        // Upstream 503 -> 503
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":503,"
                                + "\"title\":\"Indisponible\",\"content\":\"Service down.\"}"))
                .andExpect(status().isServiceUnavailable());

        // Timeout -> 504
        mvc.perform(post("/api/forum/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"authorId\":8,"
                                + "\"title\":\"Timeout User\",\"content\":\"Réponse lente.\"}"))
                .andExpect(status().isGatewayTimeout());
    }
}
