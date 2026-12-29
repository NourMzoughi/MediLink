package tn.esprit.medilink.medicalrecord.controller;

import tn.esprit.medilink.medicalrecord.chatbot.ChatbotService;
import tn.esprit.medilink.medicalrecord.dto.ChatRequest;
import tn.esprit.medilink.medicalrecord.dto.ChatResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "AI assistant", description = "Groq-powered chatbot with read access to the medical records database")
@RestController
@RequestMapping("/api/medical-records/chatbot")
@RequiredArgsConstructor
public class ChatbotController {

    private final ChatbotService chatbotService;

    @Operation(summary = "Ask the assistant a question about records, history, documents or notes")
    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return chatbotService.chat(request);
    }
}
