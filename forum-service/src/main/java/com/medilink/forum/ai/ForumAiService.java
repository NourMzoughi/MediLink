package com.medilink.forum.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.exception.ExternalServiceException;
import com.medilink.forum.repository.ForumCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Métier avancé : assistant de rédaction IA des publications des médecins.
 * Le médecin écrit le titre (le sujet) ; l'IA rédige le contenu complet de sa publication pour les patients
 * (introduction, points clés, conseils pratiques, quand consulter, message de prévention).
 * <ol>
 *   <li>clé FORUM_AI_API_KEY : API Claude (Anthropic) ;</li>
 *   <li>clé FORUM_AI_OPENAI_KEY : API compatible OpenAI — Gemini (Google), Groq, Mistral, OpenRouter… ;</li>
 *   <li>Ollama local si démarré (docker/ollama.yml).</li>
 * </ol>
 * Aucune IA ne répond : erreur 503 claire (pas de faux texte). Rien n'est publié automatiquement : le médecin relit.
 */
@Service
public class ForumAiService {

    private static final Logger log = LoggerFactory.getLogger(ForumAiService.class);
    static final int MAX_TITLE = 200;
    static final int MAX_CONTENT = 6000;

    static final String SYSTEM_PROMPT = """
            Tu es un médecin qui publie sur le forum santé MediLink (Tunisie) pour informer les patients, en français.
            On te donne le titre (le sujet) de ta publication, sa catégorie et son type.
            Rédige le CONTENU COMPLET de ta publication, comme un article de médecin clair et bienveillant,
            entre 250 et 450 mots, avec ces sections (titre de section précédé d'un emoji, puis texte ou puces « - ») :
            🩺 Introduction — pourquoi ce sujet est important ;
            📋 Ce qu'il faut savoir — 3 à 5 points clés fiables et concrets (chiffres utiles si bien établis) ;
            ✅ Conseils pratiques — ce que le patient peut faire au quotidien ;
            ⚠️ Quand consulter — signes qui doivent amener à consulter un médecin ou appeler le SAMU (190) ;
            💬 Conclusion — message de prévention, et invitation à poser ses questions en commentaire.
            Règles : informations médicales générales et prudentes ; pas de diagnostic individuel ; aucun nom commercial
            ni dosage de médicament ; pas d'invention de chiffres incertains ; ne pas inventer d'identité.
            Le sujet doit être celui du titre. Si le titre évoque une urgence vitale ou des idées suicidaires,
            commence par inviter à appeler immédiatement le SAMU (190).
            Réponds UNIQUEMENT avec un objet JSON : {"title": "titre amélioré", "content": "contenu complet"}
            (sauts de ligne \\n dans content).
            """;

    private final ForumCategoryRepository categories;
    private final ObjectMapper objectMapper;
    private final String claudeKey;
    private final String claudeModel;
    private final RestClient claude;
    private final String apiProvider;
    private final String apiModel;
    private final String apiKey;
    private final RestClient api;
    private final String ollamaModel;
    private final RestClient ollama;

    public ForumAiService(ForumCategoryRepository categories, ObjectMapper objectMapper,
                          @Value("${forum.ai.api-key:}") String claudeKey,
                          @Value("${forum.ai.model:claude-haiku-5-5}") String claudeModel,
                          @Value("${forum.ai.base-url:https://api.anthropic.com}") String claudeUrl,
                          @Value("${forum.ai.timeout-seconds:60}") int timeoutSeconds,
                          @Value("${forum.ai.ollama-url:}") String ollamaUrl,
                          @Value("${forum.ai.ollama-model:qwen2.5:1.5b}") String ollamaModel,
                          @Value("${forum.ai.ollama-timeout-seconds:140}") int ollamaTimeoutSeconds,
                          @Value("${forum.ai.openai.base-url:https://generativelanguage.googleapis.com/v1beta/openai}") String apiUrl,
                          @Value("${forum.ai.openai.api-key:}") String apiKey,
                          @Value("${forum.ai.openai.model:gemini-flash-latest}") String apiModel) {
        this.categories = categories;
        this.objectMapper = objectMapper;
        this.claudeKey = trim(claudeKey);
        this.claudeModel = claudeModel;
        this.claude = this.claudeKey.isEmpty() ? null : client(claudeUrl, 5, timeoutSeconds);
        this.apiKey = trim(apiKey);
        this.apiModel = apiModel;
        String url = trim(apiUrl).replaceAll("/+$", "");
        this.apiProvider = providerName(url);
        this.api = this.apiKey.isEmpty() || url.isEmpty() ? null : client(url, 8, timeoutSeconds);
        this.ollamaModel = ollamaModel;
        this.ollama = trim(ollamaUrl).isEmpty() ? null : client(trim(ollamaUrl), 2, ollamaTimeoutSeconds);
    }

    private static RestClient client(String baseUrl, int connectSeconds, int readSeconds) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectSeconds * 1_000);
        f.setReadTimeout(readSeconds * 1_000);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(f).build();
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    /** « gemini », « groq », « mistral », « openrouter », « openai » ou le nom d'hôte. */
    static String providerName(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        if (u.contains("generativelanguage.googleapis")) return "gemini";
        if (u.contains("groq")) return "groq";
        if (u.contains("mistral")) return "mistral";
        if (u.contains("openrouter")) return "openrouter";
        if (u.contains("openai.com")) return "openai";
        try { return java.net.URI.create(url).getHost(); } catch (RuntimeException ex) { return "api"; }
    }

    public boolean claudeEnabled() { return claude != null; }
    public boolean apiEnabled() { return api != null; }
    public boolean ollamaEnabled() { return ollama != null; }

    public String engine() {
        return claudeEnabled() ? "claude" : apiEnabled() ? apiProvider : ollamaEnabled() ? "ollama" : "aucune";
    }

    public AiDraftResponse draft(AiDraftRequest request) {
        String subject = request.keywords().trim().replaceAll("\\s+", " ");
        String category = request.categoryId() == null ? "Santé générale"
                : categories.findById(request.categoryId()).map(ForumCategory::getName).orElse("Santé générale");
        Kind kind = Kind.of(request.kind());
        String prompt = userPrompt(subject, category, kind);

        List<String> errors = new ArrayList<>();
        if (claudeEnabled()) {
            try { return withTitle(askClaude(prompt), subject); }
            catch (RuntimeException ex) {
                errors.add("Service indisponible");
                log.warn("Assistant indisponible ({})", ex.getClass().getSimpleName());
            }
        }
        if (apiEnabled()) {
            try { return withTitle(askOpenAiCompatible(prompt), subject); }
            catch (RuntimeException ex) {
                errors.add("Service indisponible");
                log.warn("Assistant indisponible ({})", ex.getClass().getSimpleName());
            }
        }
        if (ollamaEnabled()) {
            try { return withTitle(askOllama(prompt), subject); }
            catch (RuntimeException ex) {
                errors.add("Service indisponible");
                log.warn("Assistant indisponible ({})", ex.getClass().getSimpleName());
            }
        }
        if (errors.isEmpty()) {
            throw new ExternalServiceException("Assistant IA non configuré : ajoutez une clé d'API IA (FORUM_AI_OPENAI_KEY).", null);
        }
        throw new ExternalServiceException("L'IA n'a pas pu rédiger la publication (" + String.join(" ; ", errors)
                + "). Vérifiez la clé d'API IA puis réessayez.", null);
    }

    static String userPrompt(String subject, String category, Kind kind) {
        return "Titre (sujet) de ma publication : " + subject
                + "\nCatégorie du forum : " + category
                + "\nType de publication : " + kind.label
                + "\nRédige le contenu complet de cette publication de médecin pour les patients.";
    }

    // ------------------------------------------------------------------ Claude
    private AiDraftResponse askClaude(String prompt) {
        Map<String, Object> body = Map.of("model", claudeModel, "max_tokens", 2000, "system", SYSTEM_PROMPT,
                "messages", List.of(Map.of("role", "user", "content", prompt)));
        JsonNode r = claude.post().uri("/v1/messages")
                .header("x-api-key", claudeKey).header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        return parse(r == null ? "" : r.path("content").path(0).path("text").asText(""), "claude", claudeModel);
    }

    // ----------------------------------------- API compatible OpenAI (Gemini, Groq…)
    private AiDraftResponse askOpenAiCompatible(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", apiModel);
        body.put("temperature", 0.5);
        body.put("response_format", Map.of("type", "json_object"));
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", prompt)));
        if ("gemini".equals(apiProvider)) {
            body.put("reasoning_effort", "low");   // réflexion courte, réponse plus rapide
            body.put("max_tokens", 6000);
        } else {
            body.put("max_tokens", 2000);
        }
        JsonNode r = api.post().uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        return parse(r == null ? "" : r.path("choices").path(0).path("message").path("content").asText(""), apiProvider, apiModel);
    }

    // ------------------------------------------------------------------ Ollama
    private AiDraftResponse askOllama(String prompt) {
        Map<String, Object> body = Map.of("model", ollamaModel, "stream", false, "format", "json",
                "options", Map.of("temperature", 0.5, "num_predict", 1200),
                "messages", List.of(Map.of("role", "system", "content", SYSTEM_PROMPT), Map.of("role", "user", "content", prompt)));
        JsonNode r = ollama.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        return parse(r == null ? "" : r.path("message").path("content").asText(""), "ollama", ollamaModel);
    }

    /** Lit le JSON renvoyé par l'IA (tolère un bloc ```json … ``` ou du texte autour). */
    AiDraftResponse parse(String text, String source, String model) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("réponse IA sans JSON");
        }
        try {
            JsonNode json = objectMapper.readTree(text.substring(start, end + 1));
            String title = clean(json.path("title").asText(""), MAX_TITLE);
            String content = clean(asText(json.path("content")), MAX_CONTENT);
            if (content.length() < 10) {
                throw new IllegalStateException("réponse IA trop courte");
            }
            return new AiDraftResponse(title, content, source, model);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("JSON IA illisible", ex);
        }
    }

    private static AiDraftResponse withTitle(AiDraftResponse d, String subject) {
        return d.title().length() >= 5 ? d
                : new AiDraftResponse(clean(capitalize(subject), MAX_TITLE), d.content(), d.source(), d.model());
    }

    /** Les modèles renvoient parfois "content" en liste ou en objet de sections : on le remet en texte. */
    private static String asText(JsonNode node) {
        if (node.isTextual()) return node.asText();
        StringBuilder sb = new StringBuilder();
        if (node.isArray()) {
            node.forEach(n -> sb.append(asText(n)).append('\n'));
        } else if (node.isObject()) {
            node.fields().forEachRemaining(e -> sb.append(e.getKey()).append('\n').append(asText(e.getValue())).append("\n\n"));
        } else if (!node.isMissingNode() && !node.isNull()) {
            sb.append(node.asText());
        }
        return sb.toString().trim();
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String clean(String s, int max) {
        String t = s.replace("\r", "").trim();
        return t.length() <= max ? t : t.substring(0, max - 1).trim() + "…";
    }

    /** Type de publication du médecin. */
    enum Kind {
        CONSEIL("fiche conseil (informer et donner des conseils)"),
        PREVENTION("message de prévention / campagne de sensibilisation"),
        FAQ("questions fréquentes des patients, avec une réponse pour chacune (format FAQ)");
        final String label;
        Kind(String label) { this.label = label; }
        static Kind of(String value) {
            if (value == null) return CONSEIL;
            try { return valueOf(value.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { return CONSEIL; }
        }
    }
}
