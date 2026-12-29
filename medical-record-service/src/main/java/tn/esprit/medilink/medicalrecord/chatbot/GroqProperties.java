package tn.esprit.medilink.medicalrecord.chatbot;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from "groq.*". The real api-key lives in the git-ignored application-local.yml. */
@ConfigurationProperties(prefix = "groq")
public record GroqProperties(String apiKey, String baseUrl, String model) {

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.startsWith("PUT_YOUR");
    }
}
