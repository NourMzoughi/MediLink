package com.medilink.forum.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.repository.ForumCategoryRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Assistant IA : générateur local, lecture de la réponse Claude et appel HTTP réel vers un faux serveur Claude. */
class ForumAiServiceTest {

    private final ForumCategoryRepository categories = mock(ForumCategoryRepository.class);
    private final ObjectMapper json = new ObjectMapper();

    private ForumAiService service(String key, String baseUrl) {
        return new ForumAiService(categories, json, key, "claude-haiku-5-5", baseUrl, 5, "", "qwen2.5:1.5b", 5,
                "https://api.groq.com/openai/v1", "", "llama-3.3-70b-versatile");
    }

    private ForumAiService ollamaService(String ollamaUrl) {
        return new ForumAiService(categories, json, "", "claude-haiku-5-5", "http://localhost:1", 5, ollamaUrl, "qwen2.5:1.5b", 5,
                "https://api.groq.com/openai/v1", "", "llama-3.3-70b-versatile");
    }

    private ForumAiService apiService(String baseUrl, String key) {
        return new ForumAiService(categories, json, "", "claude-haiku-5-5", "http://localhost:1", 5, "", "qwen2.5:1.5b", 5,
                baseUrl, key, "llama-3.3-70b-versatile");
    }

    @Test
    void localDraftIsStructuredAndPassesForumValidation() {
        AiDraftResponse d = service("", "http://localhost:1").draft(new AiDraftRequest("fatigue après don de sang", null, null));
        assertThat(d.source()).isEqualTo("modele-local");
        assertThat(d.title()).startsWith("Fatigue après don de sang").hasSizeBetween(5, 200);
        assertThat(d.content()).contains("Contexte", "Ma question", "professionnel de santé").hasSizeGreaterThan(10);
    }

    @Test
    void urgentKeywordsAddEmergencyNumber() {
        AiDraftResponse d = service("", "http://localhost:1").draft(new AiDraftRequest("douleur thoracique la nuit", null, "QUESTION"));
        assertThat(d.content()).contains("SAMU (190)");
    }

    @Test
    void parsesClaudeJsonEvenInsideCodeBlock() {
        AiDraftResponse d = service("cle", "http://localhost:1").parseClaude(
                "Voici :\n```json\n{\"title\":\"Fatigue après un don : est-ce normal ?\",\"content\":\"Contexte\\nJ'ai donné hier.\"}\n```",
                "claude-haiku-5-5");
        assertThat(d.source()).isEqualTo("claude");
        assertThat(d.content()).contains("Contexte\nJ'ai donné hier.");
        assertThatThrownBy(() -> service("cle", "http://localhost:1").parseClaude("pas de json", "m"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void callsClaudeApiWithKeyAndFallsBackWhenItFails() throws Exception {
        AtomicReference<String> apiKey = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/v1/messages", ex -> {
            apiKey.set(ex.getRequestHeaders().getFirst("x-api-key"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = ("{\"content\":[{\"type\":\"text\",\"text\":\"{\\\"title\\\":\\\"Bien récupérer après un don\\\","
                    + "\\\"content\\\":\\\"Contexte\\\\nJe veux des conseils.\\\"}\"}]}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        fake.start();
        String url = "http://127.0.0.1:" + fake.getAddress().getPort();
        try {
            AiDraftResponse d = service("cle-de-test", url).draft(new AiDraftRequest("récupération don", null, "CONSEIL"));
            assertThat(d.source()).isEqualTo("claude");
            assertThat(d.title()).isEqualTo("Bien récupérer après un don");
            assertThat(apiKey.get()).isEqualTo("cle-de-test");
            assertThat(body.get()).contains("claude-haiku-5-5", "récupération don", "conseil");
        } finally {
            fake.stop(0);
        }
        // serveur arrêté -> pas d'erreur pour l'utilisateur : brouillon local
        AiDraftResponse fallback = service("cle-de-test", url).draft(new AiDraftRequest("récupération don", null, null));
        assertThat(fallback.source()).isEqualTo("modele-local");
    }

    @Test
    void usesLocalOllamaModelWhenNoClaudeKey() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/api/chat", ex -> {
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            // petit modèle : "content" renvoyé sous forme d'objet de sections
            byte[] out = ("{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"title\\\":\\\"Fatigue après un don\\\","
                    + "\\\"content\\\":{\\\"Contexte\\\":\\\"J'ai donné mon sang hier.\\\",\\\"Ma question\\\":\\\"Est-ce normal ?\\\"}}\"},\"done\":true}")
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        fake.start();
        String url = "http://127.0.0.1:" + fake.getAddress().getPort();
        try {
            AiDraftResponse d = ollamaService(url).draft(new AiDraftRequest("Fatigue après un don de sang", null, "QUESTION"));
            assertThat(d.source()).isEqualTo("ollama");
            assertThat(d.model()).isEqualTo("qwen2.5:1.5b");
            assertThat(d.content()).contains("Contexte", "J'ai donné mon sang hier.", "Ma question", "Est-ce normal ?");
            assertThat(body.get()).contains("\"format\":\"json\"", "qwen2.5:1.5b", "Fatigue après un don de sang");
        } finally {
            fake.stop(0);
        }
        // Ollama arrêté -> brouillon de secours, sans erreur pour l'utilisateur
        assertThat(ollamaService(url).draft(new AiDraftRequest("Fatigue", null, null)).source()).isEqualTo("modele-local");
    }

    @Test
    void callsOpenAiCompatibleApiLikeGroq() throws Exception {
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/openai/v1/chat/completions", ex -> {
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = ("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":"
                    + "\"{\\\"title\\\":\\\"Bien récupérer après un don de sang\\\",\\\"content\\\":"
                    + "\\\"📌 Contexte\\\\nJ'ai donné mon sang.\\\\n\\\\n❓ Ma question\\\\nComment récupérer ?\\\"}\"}}]}")
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        fake.start();
        String url = "http://127.0.0.1:" + fake.getAddress().getPort() + "/openai/v1";
        try {
            AiDraftResponse d = apiService(url, "gsk_cle_de_test").draft(new AiDraftRequest("Bien récupérer après un don de sang", null, "QUESTION"));
            assertThat(d.source()).isEqualTo("127.0.0.1");
            assertThat(d.model()).isEqualTo("llama-3.3-70b-versatile");
            assertThat(d.content()).contains("📌 Contexte\nJ'ai donné mon sang.", "❓ Ma question");
            assertThat(auth.get()).isEqualTo("Bearer gsk_cle_de_test");
            assertThat(body.get()).contains("\"json_object\"", "llama-3.3-70b-versatile", "Bien récupérer après un don de sang");
        } finally {
            fake.stop(0);
        }
        assertThat(ForumAiService.providerName("https://api.groq.com/openai/v1")).isEqualTo("groq");
        assertThat(ForumAiService.providerName("https://generativelanguage.googleapis.com/v1beta/openai")).isEqualTo("gemini");
        // API en panne -> brouillon de secours
        assertThat(apiService(url, "gsk_cle_de_test").draft(new AiDraftRequest("Fatigue", null, null)).source()).isEqualTo("modele-local");
    }
}
