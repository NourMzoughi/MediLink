package com.medilink.forum.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.exception.ExternalServiceException;
import com.medilink.forum.repository.ForumCategoryRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Assistant IA : vrais appels HTTP vers de faux serveurs (Claude, API compatible OpenAI, Ollama) et erreurs claires. */
class ForumAiServiceTest {

    private final ForumCategoryRepository categories = mock(ForumCategoryRepository.class);
    private final ObjectMapper json = new ObjectMapper();

    private ForumAiService service(String claudeKey, String claudeUrl, String ollamaUrl, String apiUrl, String apiKey) {
        return new ForumAiService(categories, json, claudeKey, "claude-haiku-5-5", claudeUrl, 5,
                ollamaUrl, "qwen2.5:1.5b", 5, apiUrl, apiKey, "gemini-flash-latest");
    }

    /** Faux serveur qui répond toujours `response` sur `path` et mémorise la requête. */
    private static HttpServer fake(String path, String response, AtomicReference<String> auth, AtomicReference<String> body) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, ex -> {
            String a = ex.getRequestHeaders().getFirst("Authorization");
            auth.set(a != null ? a : ex.getRequestHeaders().getFirst("x-api-key"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = response.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        return server;
    }

    private static String url(HttpServer s, String prefix) {
        return "http://127.0.0.1:" + s.getAddress().getPort() + prefix;
    }

    /** Contenu JSON {title, content} encodé comme chaîne JSON (ce que renvoient les API). */
    private String asJsonString(String title, String content) throws Exception {
        return json.writeValueAsString(json.writeValueAsString(java.util.Map.of("title", title, "content", content)));
    }

    @Test
    void geminiWritesTheDoctorsPublicationFromTheTitle() throws Exception {
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        String article = "🩺 Introduction\nLe don de sang sauve des vies.\n\n📋 Ce qu'il faut savoir\n- Le corps reconstitue le volume en 24 à 48 h.\n\n"
                + "✅ Conseils pratiques\n- Buvez beaucoup d'eau.\n\n⚠️ Quand consulter\n- Malaise prolongé.\n\n💬 Conclusion\nPosez vos questions en commentaire.";
        HttpServer server = fake("/v1beta/openai/chat/completions",
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":" + asJsonString("Bien récupérer après un don de sang", article) + "}}]}",
                auth, body);
        try {
            AiDraftResponse d = service("", "http://localhost:1", "", url(server, "/v1beta/openai"), "AQ.cle-gemini-de-test")
                    .draft(new AiDraftRequest("Bien récupérer après un don de sang", null, "CONSEIL"));
            assertThat(d.model()).isEqualTo("gemini-flash-latest");
            assertThat(d.content()).contains("🩺 Introduction", "✅ Conseils pratiques", "⚠️ Quand consulter");
            assertThat(auth.get()).isEqualTo("Bearer AQ.cle-gemini-de-test");
            assertThat(body.get()).contains("\"json_object\"", "gemini-flash-latest", "Bien récupérer après un don de sang",
                    "médecin", "fiche conseil");
        } finally {
            server.stop(0);
        }
        assertThat(ForumAiService.providerName("https://generativelanguage.googleapis.com/v1beta/openai")).isEqualTo("gemini");
        assertThat(ForumAiService.providerName("https://api.groq.com/openai/v1")).isEqualTo("groq");
    }

    @Test
    void claudeIsUsedFirstWhenItsKeyIsSet() throws Exception {
        AtomicReference<String> key = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = fake("/v1/messages",
                "{\"content\":[{\"type\":\"text\",\"text\":" + asJsonString("Prévenir le diabète", "🩺 Introduction\nLe diabète progresse.") + "}]}",
                key, body);
        try {
            AiDraftResponse d = service("cle-claude", url(server, ""), "", "http://localhost:1", "")
                    .draft(new AiDraftRequest("Prévenir le diabète", null, "PREVENTION"));
            assertThat(d.source()).isEqualTo("claude");
            assertThat(key.get()).isEqualTo("cle-claude");
            assertThat(body.get()).contains("prévention");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void ollamaSectionsReturnedAsObjectAreTurnedIntoText() throws Exception {
        AtomicReference<String> ignored = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        String inner = "{\"title\":\"Sommeil et stress\",\"content\":{\"🩺 Introduction\":\"Le sommeil protège.\",\"✅ Conseils\":\"Horaires réguliers.\"}}";
        HttpServer server = fake("/api/chat", "{\"message\":{\"content\":" + json.writeValueAsString(inner) + "},\"done\":true}", ignored, body);
        try {
            AiDraftResponse d = service("", "http://localhost:1", url(server, ""), "http://localhost:1", "")
                    .draft(new AiDraftRequest("Sommeil et stress", null, "FAQ"));
            assertThat(d.source()).isEqualTo("ollama");
            assertThat(d.content()).contains("🩺 Introduction", "Le sommeil protège.", "Horaires réguliers.");
            assertThat(body.get()).contains("\"format\":\"json\"", "FAQ");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void noFakeTextWhenNoAiAnswers() {
        assertThatThrownBy(() -> service("", "http://localhost:1", "", "http://localhost:1", "")
                .draft(new AiDraftRequest("Don de sang", null, null)))
                .isInstanceOf(ExternalServiceException.class).hasMessageContaining("non configuré");
        // clé présente mais API injoignable : erreur explicite (503), jamais de faux contenu
        assertThatThrownBy(() -> service("", "http://localhost:1", "", "http://127.0.0.1:1/v1beta/openai", "AQ.test")
                .draft(new AiDraftRequest("Don de sang", null, null)))
                .isInstanceOf(ExternalServiceException.class).hasMessageContaining("Vérifiez la clé");
    }

    @Test
    void parsesJsonInsideCodeBlock() {
        AiDraftResponse d = service("", "http://localhost:1", "", "http://localhost:1", "").parse(
                "Voici :\n```json\n{\"title\":\"Fatigue après un don\",\"content\":\"🩺 Introduction\\nTexte.\"}\n```", "gemini", "m");
        assertThat(d.content()).isEqualTo("🩺 Introduction\nTexte.");
        assertThatThrownBy(() -> service("", "http://localhost:1", "", "http://localhost:1", "").parse("pas de json", "gemini", "m"))
                .isInstanceOf(IllegalStateException.class);
    }
}
