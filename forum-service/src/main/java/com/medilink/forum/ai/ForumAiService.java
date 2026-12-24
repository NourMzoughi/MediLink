package com.medilink.forum.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.entity.ForumCategory;
import com.medilink.forum.repository.ForumCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Métier avancé : assistant de rédaction IA. À partir de quelques mots, propose une publication structurée
 * (titre + message) adaptée à la catégorie du forum.
 * <ol>
 *   <li>clé FORUM_AI_API_KEY présente : API Claude (Anthropic, /v1/messages) ;</li>
 *   <li>clé FORUM_AI_OPENAI_KEY présente : API compatible OpenAI (/chat/completions) — Groq par défaut
 *       (gratuit, llama-3.3-70b-versatile), ou Gemini / Mistral / OpenAI en changeant FORUM_AI_OPENAI_URL et le modèle ;</li>
 *   <li>sinon : modèle de langage local et gratuit Ollama (docker/ollama.yml, modèle qwen2.5:1.5b par défaut) ;</li>
 *   <li>si aucune IA ne répond : générateur de secours à base de modèles (la démo ne tombe jamais en panne).</li>
 * </ol>
 * Le texte n'est jamais publié automatiquement : l'utilisateur le relit, le modifie puis publie.
 */
@Service
public class ForumAiService {

    private static final Logger log = LoggerFactory.getLogger(ForumAiService.class);
    static final int MAX_TITLE = 200;
    static final int MAX_CONTENT = 4000;

    private static final String SYSTEM_PROMPT = """
            Tu aides des patients à rédiger une publication pour le forum santé MediLink (Tunisie), en français.
            À partir des mots-clés et de la catégorie, écris une publication claire et bien structurée :
            - un titre précis (10 à 120 caractères), sous forme de question si c'est une question ;
            - un message de 80 à 220 mots avec des sections courtes : « Contexte », « Ma question » (ou « Mon conseil » /
              « Mon expérience »), « Ce que je sais déjà », puis une ligne finale invitant à consulter un professionnel.
            Règles : aucun diagnostic, aucun nom ni dosage de médicament, pas de données personnelles inventées
            (ni nom, ni âge précis), ton bienveillant. Si les mots-clés évoquent une urgence vitale ou des idées suicidaires,
            le message doit inviter à appeler immédiatement le SAMU (190) ou les urgences.
            Réponds UNIQUEMENT avec un objet JSON : {"title": "...", "content": "..."} (sauts de ligne \\n dans content).
            """;

    private final ForumCategoryRepository categories;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final RestClient client;
    private final String ollamaUrl;
    private final String ollamaModel;
    private final RestClient ollama;
    private final String apiProvider;
    private final String apiModel;
    private final String apiKeyOpenAi;
    private final RestClient openAi;

    public ForumAiService(ForumCategoryRepository categories, ObjectMapper objectMapper,
                          @Value("${forum.ai.api-key:}") String apiKey,
                          @Value("${forum.ai.model:claude-haiku-5-5}") String model,
                          @Value("${forum.ai.base-url:https://api.anthropic.com}") String baseUrl,
                          @Value("${forum.ai.timeout-seconds:25}") int timeoutSeconds,
                          @Value("${forum.ai.ollama-url:http://localhost:11434}") String ollamaUrl,
                          @Value("${forum.ai.ollama-model:qwen2.5:1.5b}") String ollamaModel,
                          @Value("${forum.ai.ollama-timeout-seconds:140}") int ollamaTimeoutSeconds,
                          @Value("${forum.ai.openai.base-url:https://api.groq.com/openai/v1}") String openAiUrl,
                          @Value("${forum.ai.openai.api-key:}") String openAiKey,
                          @Value("${forum.ai.openai.model:llama-3.3-70b-versatile}") String openAiModel) {
        this.categories = categories;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(timeoutSeconds * 1_000);
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.ollamaUrl = ollamaUrl == null ? "" : ollamaUrl.trim();
        this.ollamaModel = ollamaModel;
        SimpleClientHttpRequestFactory slow = new SimpleClientHttpRequestFactory();
        slow.setConnectTimeout(2_000);                       // Ollama absent : repli immédiat
        slow.setReadTimeout(ollamaTimeoutSeconds * 1_000);   // génération sur CPU : jusqu'à ~2 min
        this.ollama = this.ollamaUrl.isEmpty() ? null
                : RestClient.builder().baseUrl(this.ollamaUrl).requestFactory(slow).build();
        this.apiKeyOpenAi = openAiKey == null ? "" : openAiKey.trim();
        this.apiModel = openAiModel;
        String url = openAiUrl == null ? "" : openAiUrl.trim().replaceAll("/+$", "");
        this.apiProvider = providerName(url);
        SimpleClientHttpRequestFactory api = new SimpleClientHttpRequestFactory();
        api.setConnectTimeout(5_000);
        api.setReadTimeout(Math.max(timeoutSeconds, 45) * 1_000);
        this.openAi = this.apiKeyOpenAi.isEmpty() || url.isEmpty() ? null
                : RestClient.builder().baseUrl(url).requestFactory(api).build();
    }

    /** « groq », « gemini », « mistral », « openai » ou le nom d'hôte : affiché sous le bouton du front. */
    static String providerName(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        if (u.contains("groq")) return "groq";
        if (u.contains("generativelanguage.googleapis")) return "gemini";
        if (u.contains("mistral")) return "mistral";
        if (u.contains("openrouter")) return "openrouter";
        if (u.contains("openai.com")) return "openai";
        try { return java.net.URI.create(url).getHost(); } catch (RuntimeException ex) { return "api"; }
    }

    public boolean apiEnabled() {
        return openAi != null;
    }

    public boolean ollamaEnabled() {
        return ollama != null;
    }

    public String engine() {
        return claudeEnabled() ? "claude" : apiEnabled() ? apiProvider : ollamaEnabled() ? "ollama" : "modele-local";
    }

    public boolean claudeEnabled() {
        return !apiKey.isEmpty();
    }

    public AiDraftResponse draft(AiDraftRequest request) {
        String keywords = request.keywords().trim().replaceAll("\\s+", " ");
        String category = request.categoryId() == null ? "Santé générale"
                : categories.findById(request.categoryId()).map(ForumCategory::getName).orElse("Santé générale");
        Kind kind = Kind.of(request.kind());

        if (claudeEnabled()) {
            try {
                return askClaude(keywords, category, kind);
            } catch (RuntimeException ex) {
                log.warn("API Claude indisponible ({}), essai suivant", ex.getMessage());
            }
        }
        if (apiEnabled()) {
            try {
                return askOpenAiCompatible(keywords, category, kind);
            } catch (RuntimeException ex) {
                log.warn("API IA {} indisponible ({}), essai suivant", apiProvider, ex.getMessage());
            }
        }
        if (ollamaEnabled()) {
            try {
                return askOllama(keywords, category, kind);
            } catch (RuntimeException ex) {
                log.warn("Ollama indisponible ({}), brouillon de secours", ex.getMessage());
            }
        }
        return localDraft(keywords, category, kind);
    }

    // ------------------------------------------------------------------ Claude
    private AiDraftResponse askClaude(String keywords, String category, Kind kind) {
        Map<String, Object> body = Map.of(
                "model", model,
                "max_tokens", 900,
                "system", SYSTEM_PROMPT,
                "messages", List.of(Map.of("role", "user", "content", userPrompt(keywords, category, kind))));
        JsonNode response = client.post().uri("/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        String text = response == null ? "" : response.path("content").path(0).path("text").asText("");
        return withTitle(parseClaude(text, model), keywords);
    }

    /** Titre absent ou trop court dans la réponse de l'IA : on reprend les mots de l'utilisateur. */
    private static AiDraftResponse withTitle(AiDraftResponse d, String keywords) {
        return d.title().length() >= 5 ? d
                : new AiDraftResponse(clean(capitalize(keywords), MAX_TITLE), d.content(), d.source(), d.model());
    }

    // ------------------------------------------------- API compatible OpenAI (Groq…)
    private AiDraftResponse askOpenAiCompatible(String keywords, String category, Kind kind) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("model", apiModel);
        body.put("temperature", 0.6);
        body.put("response_format", Map.of("type", "json_object"));
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", userPrompt(keywords, category, kind))));
        if ("gemini".equals(apiProvider)) {
            // les modèles Gemini récents « réfléchissent » avant de répondre : réflexion courte et place pour la réponse
            body.put("reasoning_effort", "low");
            body.put("max_tokens", 4096);
        } else {
            body.put("max_tokens", 1200);
        }
        JsonNode response = openAi.post().uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKeyOpenAi)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        String text = response == null ? "" : response.path("choices").path(0).path("message").path("content").asText("");
        AiDraftResponse parsed = withTitle(parseClaude(text, apiModel), keywords);
        return new AiDraftResponse(parsed.title(), parsed.content(), apiProvider, apiModel);
    }

    // ------------------------------------------------------------------ Ollama
    private AiDraftResponse askOllama(String keywords, String category, Kind kind) {
        Map<String, Object> body = Map.of(
                "model", ollamaModel,
                "stream", false,
                "format", "json",
                "options", Map.of("temperature", 0.6, "num_predict", 700),
                "messages", List.of(
                        Map.of("role", "system", "content", SYSTEM_PROMPT),
                        Map.of("role", "user", "content", userPrompt(keywords, category, kind))));
        JsonNode response = ollama.post().uri("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        String text = response == null ? "" : response.path("message").path("content").asText("");
        AiDraftResponse parsed = withTitle(parseClaude(text, ollamaModel), keywords);
        return new AiDraftResponse(parsed.title(), parsed.content(), "ollama", ollamaModel);
    }

    private static String userPrompt(String keywords, String category, Kind kind) {
        return "Catégorie du forum : " + category + "\nType de publication : " + kind.label
                + "\nTitre ou mots-clés écrits par l'utilisateur : " + keywords
                + "\nRédige le message complet de cette publication (sections Contexte, "
                + (kind == Kind.CONSEIL ? "Mon conseil" : kind == Kind.TEMOIGNAGE ? "Mon expérience" : "Ma question")
                + ", Ce que je sais déjà, puis une phrase invitant à consulter un professionnel).";
    }

    /** Lit le JSON renvoyé par Claude (tolère un bloc ```json … ``` ou du texte autour). */
    AiDraftResponse parseClaude(String text, String usedModel) {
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
            return new AiDraftResponse(title, content, "claude", usedModel);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("JSON IA illisible", ex);
        }
    }

    /** Les petits modèles renvoient parfois "content" en liste ou en objet de sections : on le remet en texte. */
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

    // ---------------------------------------------------------- modèle local
    AiDraftResponse localDraft(String keywords, String category, Kind kind) {
        String subject = capitalize(keywords);
        String lower = keywords.toLowerCase(Locale.ROOT);
        String title = switch (kind) {
            case CONSEIL -> "Conseil : " + subject + " (" + category + ")";
            case TEMOIGNAGE -> "Mon expérience : " + subject;
            default -> subject + " : avez-vous des conseils ?";
        };
        StringBuilder c = new StringBuilder();
        if (isUrgent(lower)) {
            c.append("⚠️ Si la situation est urgente, appelez immédiatement le SAMU (190) ou rendez-vous aux urgences.\n\n");
        }
        c.append("📌 Contexte\n")
         .append(switch (kind) {
             case CONSEIL -> "Je souhaite partager un conseil sur « " + keywords + " » qui pourrait aider d'autres membres.";
             case TEMOIGNAGE -> "Je partage mon expérience au sujet de « " + keywords + " ».";
             default -> "Je me pose des questions au sujet de « " + keywords + " ».";
         }).append('\n').append(categoryContext(category)).append("\n\n");
        c.append(switch (kind) {
            case CONSEIL -> "💡 Mon conseil\n- Point principal : …\n- Pourquoi cela m'a aidé : …\n\n";
            case TEMOIGNAGE -> "🗣️ Mon expérience\n- Ce qui s'est passé : …\n- Ce que j'en retiens : …\n\n";
            default -> "❓ Ma question\n" + questionsFor(category, keywords) + "\n\n";
        });
        c.append("✅ Ce que je sais déjà\n- …\n\n")
         .append("ℹ️ Ces échanges ne remplacent pas l'avis d'un médecin ou d'un pharmacien : en cas de doute, consultez un professionnel de santé.");
        return new AiDraftResponse(clean(title, MAX_TITLE), clean(c.toString(), MAX_CONTENT), "modele-local", "modèle local");
    }

    private static String categoryContext(String category) {
        String c = category.toLowerCase(Locale.ROOT);
        if (c.contains("sang")) return "Catégorie Don de sang : délais entre deux dons, conditions pour donner, récupération après le don.";
        if (c.contains("nutrition")) return "Catégorie Nutrition : habitudes alimentaires, équilibre des repas, hydratation.";
        if (c.contains("mentale")) return "Catégorie Santé mentale : stress, sommeil, moral — un espace bienveillant et sans jugement.";
        if (c.contains("chronique")) return "Catégorie Maladies chroniques : suivi au quotidien, rendez-vous, mode de vie.";
        return "Catégorie " + category + ".";
    }

    private static String questionsFor(String category, String keywords) {
        String c = category.toLowerCase(Locale.ROOT);
        if (c.contains("sang")) {
            return "- Est-ce normal de ressentir « " + keywords + " » autour d'un don de sang ?\n"
                    + "- Combien de temps faut-il attendre avant le prochain don ?\n- Quels conseils pour bien récupérer ?";
        }
        if (c.contains("nutrition")) {
            return "- Quelles habitudes alimentaires recommandez-vous pour « " + keywords + " » ?\n- Des idées de repas simples ?";
        }
        if (c.contains("mentale")) {
            return "- Comment gérez-vous « " + keywords + " » au quotidien ?\n- Qu'est-ce qui vous a aidé à aller mieux ?";
        }
        return "- Quelqu'un a-t-il déjà vécu « " + keywords + " » ?\n- Quels conseils pratiques pouvez-vous partager ?";
    }

    private static boolean isUrgent(String lower) {
        return List.of("suicid", "douleur thoracique", "poitrine", "inconscient", "hémorragie", "hemorragie",
                "étouff", "etouff", "avc", "overdose").stream().anyMatch(lower::contains);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String clean(String s, int max) {
        String t = s.replace("\r", "").trim();
        return t.length() <= max ? t : t.substring(0, max - 1).trim() + "…";
    }

    enum Kind {
        QUESTION("question"), CONSEIL("conseil"), TEMOIGNAGE("témoignage");
        final String label;
        Kind(String label) { this.label = label; }
        static Kind of(String value) {
            if (value == null) return QUESTION;
            try { return valueOf(value.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { return QUESTION; }
        }
    }
}
