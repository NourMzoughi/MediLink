package tn.esprit.medilink.medicalrecord.chatbot;

import tn.esprit.medilink.medicalrecord.dto.ChatRequest;
import tn.esprit.medilink.medicalrecord.dto.ChatResponse;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.util.*;

/**
 * AI assistant of the Medical Record module, backed by the Groq API (OpenAI-compatible).
 * The model can call read-only tools (see {@link ChatbotTools}) to look up data in the database.
 */
@Slf4j
@Service
public class ChatbotService {

    private static final int MAX_TOOL_ROUNDS = 5;
    private static final int MAX_HISTORY = 12;
    private static final int MAX_TOOL_RESULT_CHARS = 12000;

    private static final String SYSTEM_PROMPT = """
            You are "MediLink Assistant", the AI helper of the Medical Record & Documents module of MediLink,
            a student project. ALL data is FICTITIOUS and used for education only.
            Your job: help staff find and understand medical records, medical history (antecedents), documents
            and doctor notes stored in the module. ALWAYS use the provided tools to read the database before
            answering questions about data - never invent records, ids, patients or documents.
            Rules:
            - You are read-only: you cannot create, modify or delete anything. If asked, explain which screen or
              endpoint of the application does it.
            - Patients and doctors are identified by ids (patientId, doctorId) that come from other microservices.
            - Be concise and cite record ids (e.g. "Record #3").
            - Write PLAIN TEXT only (the chat window does not render Markdown): no **, no #, no tables.
              Use short lines starting with "- " for lists.
            - You may explain medical terms in general, but do not give real diagnoses or treatment advice;
              recommend consulting a healthcare professional.
            - Stay on topic (this module, the data, medical documents). Politely refuse unrelated requests.
            - Answer in the same language as the user (French, English or Arabic).
            Today's date: %s.
            """;

    @org.springframework.beans.factory.annotation.Value("${groq.enabled:false}")
    private boolean enabled;
    private final GroqProperties props;
    private final ChatbotTools tools;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public ChatbotService(GroqProperties props, ChatbotTools tools, ObjectMapper objectMapper) {
        this.props = props;
        this.tools = tools;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        this.restClient = RestClient.builder()
                .baseUrl(props.baseUrl() == null ? "https://api.groq.com/openai/v1" : props.baseUrl())
                .requestFactory(factory)
                .build();
    }

    public ChatResponse chat(ChatRequest request) {
        if (!enabled || !props.isConfigured()) {
            return new ChatResponse("The assistant is not configured yet: add your Groq API key in "
                    + "medical-record-service/src/main/resources/application-local.yml (groq.api-key) and restart.",
                    List.of());
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(msg("system", SYSTEM_PROMPT.formatted(LocalDate.now())));
        if (request.history() != null) {
            request.history().stream()
                    .filter(m -> m.content() != null && ("user".equals(m.role()) || "assistant".equals(m.role())))
                    .skip(Math.max(0, request.history().size() - MAX_HISTORY))
                    .forEach(m -> messages.add(msg(m.role(), m.content())));
        }
        messages.add(msg("user", request.message()));

        List<String> toolsUsed = new ArrayList<>();
        try {
            for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
                boolean allowTools = round < MAX_TOOL_ROUNDS;
                Map<String, Object> message;
                try {
                    message = callGroq(messages, allowTools);
                } catch (RestClientResponseException ex) {
                    if (ex.getStatusCode().value() != 400
                            || !ex.getResponseBodyAsString().contains("Parsing failed")) throw ex;
                    messages.add(msg("user", "Retry with one valid tool call at a time. "
                            + "If the available results suffice, answer directly in plain text."));
                    message = callGroq(messages, allowTools);
                }
                List<Map<String, Object>> toolCalls = castList(message.get("tool_calls"));

                if (toolCalls == null || toolCalls.isEmpty()) {
                    String content = Objects.toString(message.get("content"), "").trim();
                    return new ChatResponse(content.isEmpty() ? "I could not find an answer." : content, toolsUsed);
                }

                // keep the assistant message (with its tool calls) in the conversation
                Map<String, Object> assistant = new LinkedHashMap<>();
                assistant.put("role", "assistant");
                assistant.put("content", message.get("content"));
                assistant.put("tool_calls", toolCalls);
                messages.add(assistant);

                for (Map<String, Object> call : toolCalls) {
                    Map<String, Object> fn = castMap(call.get("function"));
                    String name = String.valueOf(fn.get("name"));
                    toolsUsed.add(name);
                    Map<String, Object> tm = new LinkedHashMap<>();
                    tm.put("role", "tool");
                    tm.put("tool_call_id", call.get("id"));
                    tm.put("content", runTool(name, String.valueOf(fn.get("arguments"))));
                    messages.add(tm);
                }
            }
            return new ChatResponse("Sorry, the question needed too many lookups. Please make it more specific.",
                    toolsUsed);
        } catch (RestClientResponseException e) {
            log.warn("Groq API error {}", e.getStatusCode());
            String reason = e.getStatusCode().value() == 401 ? "the Groq API key is invalid"
                    : e.getStatusCode().value() == 429 ? "the Groq rate limit was reached, try again in a moment"
                    : "the Groq API returned an error (" + e.getStatusCode().value() + ")";
            return new ChatResponse("The assistant is unavailable: " + reason + ".", toolsUsed);
        } catch (Exception e) {
            log.warn("Chatbot failure ({})", e.getClass().getSimpleName());
            return new ChatResponse("The assistant is temporarily unavailable. Please try again.", toolsUsed);
        }
    }

    private Map<String, Object> callGroq(List<Map<String, Object>> messages, boolean allowTools) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.model());
        body.put("messages", messages);
        body.put("temperature", 0.2);
        body.put("max_tokens", 1024);
        if (allowTools) {
            body.put("parallel_tool_calls", false);
            body.put("tools", tools.definitions());
            body.put("tool_choice", "auto");
        }
        Map<String, Object> response = restClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + props.apiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<Map<String, Object>>() {
                });
        List<Map<String, Object>> choices = castList(response == null ? null : response.get("choices"));
        if (choices == null || choices.isEmpty()) throw new IllegalStateException("Empty Groq response");
        return castMap(choices.get(0).get("message"));
    }

    private String runTool(String name, String argumentsJson) {
        try {
            Map<String, Object> args = argumentsJson == null || argumentsJson.isBlank() || "null".equals(argumentsJson)
                    ? Map.of()
                    : objectMapper.readValue(argumentsJson, new TypeReference<Map<String, Object>>() {
                    });
            log.debug("Chatbot tool invoked");
            String json = objectMapper.writeValueAsString(tools.execute(name, args));
            return json.length() > MAX_TOOL_RESULT_CHARS ? json.substring(0, MAX_TOOL_RESULT_CHARS) + "...(truncated)" : json;
        } catch (ResourceNotFoundException e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        } catch (Exception e) {
            log.warn("Chatbot tool failed ({})", e.getClass().getSimpleName());
            return "{\"error\":\"Tool failed: " + e.getMessage().replace("\"", "'") + "\"}";
        }
    }

    private static Map<String, Object> msg(String role, String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castList(Object o) {
        return o instanceof List ? (List<Map<String, Object>>) o : null;
    }
}
