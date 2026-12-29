package tn.esprit.medilink.medicalrecord.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChatRequest(
        @NotBlank @Size(max = 2000) String message,
        List<ChatMessage> history) {

    /** role = "user" or "assistant" */
    public record ChatMessage(String role, String content) {
    }
}
