package com.medilink.forum.moderation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Troisième avis, facultatif : une IA générative (même configuration que l'assistant de rédaction :
 * Claude, API compatible OpenAI — Gemini par défaut — ou Ollama) évalue la toxicité en tenant compte du contexte
 * (« je suis crevé », « parasite intestinal » ne sont pas des insultes). Sans clé configurée, ou en cas d'erreur,
 * la modération continue avec le lexique et le modèle ML seuls.
 */
@Component
public class LlmToxicityClassifier {

    private static final Logger log = LoggerFactory.getLogger(LlmToxicityClassifier.class);

    static final String PROMPT = """
            Tu es le modérateur du forum santé MediLink (Tunisie). Évalue si le commentaire suivant est toxique :
            insultes, vulgarité, agressivité ou menaces, irrespect ou mépris, harcèlement, propos discriminatoires.
            Le commentaire peut être en français, en darija (lettres latines ou arabes), en arabe ou en anglais.
            Le vocabulaire médical (sein, parasite, selles…) et la fatigue ou la colère contre une maladie ne sont pas toxiques.
            Réponds UNIQUEMENT en JSON : {"score": 0-100, "categories": ["Insulte"|"Vulgarité"|"Agressivité / menace"|
            "Irrespect / mépris"|"Harcèlement"|"Propos discriminatoire"], "explanation": "une phrase en français"}
            """;

    /** Avis de l'IA générative. */
    public record LlmVerdict(int score, List<String> categories, String explanation, String engine) { }

    private final ObjectMapper json;
    private final boolean enabled;
    private final String claudeKey, claudeModel, apiKey, apiModel, apiProvider, ollamaModel;
    private final RestClient claude, api, ollama;

    public LlmToxicityClassifier(ObjectMapper json,
                                 @Value("${forum.moderation.llm-enabled:true}") boolean enabled,
                                 @Value("${forum.ai.api-key:}") String claudeKey,
                                 @Value("${forum.ai.model:claude-haiku-5-5}") String claudeModel,
                                 @Value("${forum.ai.base-url:https://api.anthropic.com}") String claudeUrl,
                                 @Value("${forum.ai.openai.base-url:https://generativelanguage.googleapis.com/v1beta/openai}") String apiUrl,
                                 @Value("${forum.ai.openai.api-key:}") String apiKey,
                                 @Value("${forum.ai.openai.model:gemini-flash-latest}") String apiModel,
                                 @Value("${forum.ai.ollama-url:}") String ollamaUrl,
                                 @Value("${forum.ai.ollama-model:qwen2.5:1.5b}") String ollamaModel,
                                 @Value("${forum.moderation.llm-timeout-seconds:12}") int timeoutSeconds) {
        this.json = json;
        this.enabled = enabled;
        this.claudeKey = trim(claudeKey);
        this.claudeModel = claudeModel;
        this.apiKey = trim(apiKey);
        this.apiModel = apiModel;
        String url = trim(apiUrl).replaceAll("/+$", "");
        this.apiProvider = url.contains("generativelanguage") ? "gemini" : url.contains("groq") ? "groq" : "api";
        this.ollamaModel = ollamaModel;
        // délai court : la publication d'un commentaire ne doit pas attendre longtemps l'IA
        this.claude = this.claudeKey.isEmpty() ? null : client(claudeUrl, timeoutSeconds);
        this.api = this.apiKey.isEmpty() || url.isEmpty() ? null : client(url, timeoutSeconds);
        this.ollama = trim(ollamaUrl).isEmpty() ? null : client(trim(ollamaUrl), timeoutSeconds * 3);
    }

    private static String trim(String s) { return s == null ? "" : s.trim(); }

    private static RestClient client(String baseUrl, int readSeconds) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3_000);
        f.setReadTimeout(readSeconds * 1_000);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(f).build();
    }

    public boolean available() {
        return enabled && (claude != null || api != null || ollama != null);
    }

    public Optional<LlmVerdict> classify(String comment) {
        if (!available()) return Optional.empty();
        String user = "Commentaire : « " + comment.replace("»", "\"") + " »";
        try {
            if (claude != null) {
                JsonNode r = claude.post().uri("/v1/messages").header("x-api-key", claudeKey)
                        .header("anthropic-version", "2023-06-01").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("model", claudeModel, "max_tokens", 300, "system", PROMPT,
                                "messages", List.of(Map.of("role", "user", "content", user))))
                        .retrieve().body(JsonNode.class);
                return parse(r == null ? "" : r.path("content").path(0).path("text").asText(""), "claude");
            }
            if (api != null) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("model", apiModel);
                body.put("temperature", 0);
                body.put("response_format", Map.of("type", "json_object"));
                body.put("messages", List.of(Map.of("role", "system", "content", PROMPT), Map.of("role", "user", "content", user)));
                if ("gemini".equals(apiProvider)) {
                    body.put("reasoning_effort", "low");
                    body.put("max_tokens", 1500);
                } else {
                    body.put("max_tokens", 300);
                }
                JsonNode r = api.post().uri("/chat/completions").header("Authorization", "Bearer " + apiKey)
                        .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
                return parse(r == null ? "" : r.path("choices").path(0).path("message").path("content").asText(""), apiProvider);
            }
            JsonNode r = ollama.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", ollamaModel, "stream", false, "format", "json", "options", Map.of("temperature", 0),
                            "messages", List.of(Map.of("role", "system", "content", PROMPT), Map.of("role", "user", "content", user))))
                    .retrieve().body(JsonNode.class);
            return parse(r == null ? "" : r.path("message").path("content").asText(""), "ollama");
        } catch (RuntimeException ex) {
            log.warn("Modération IA générative indisponible ({}) : lexique + modèle ML seuls", ex.getMessage());
            return Optional.empty();
        }
    }

    Optional<LlmVerdict> parse(String text, String engine) {
        int a = text.indexOf('{'), b = text.lastIndexOf('}');
        if (a < 0 || b <= a) return Optional.empty();
        try {
            JsonNode n = json.readTree(text.substring(a, b + 1));
            if (!n.has("score")) return Optional.empty();
            int score = Math.max(0, Math.min(100, n.path("score").asInt()));
            List<String> cats = new ArrayList<>();
            n.path("categories").forEach(c -> cats.add(c.asText()));
            return Optional.of(new LlmVerdict(score, cats, n.path("explanation").asText(""), engine));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
}
