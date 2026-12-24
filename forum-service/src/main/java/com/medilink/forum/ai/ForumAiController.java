package com.medilink.forum.ai;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/forum/ai")
@Tag(name = "Assistant IA", description = "Rédaction d'une publication structurée à partir de quelques mots")
public class ForumAiController {

    private final ForumAiService ai;

    public ForumAiController(ForumAiService ai) {
        this.ai = ai;
    }

    @PostMapping("/draft")
    @Operation(summary = "Proposer un titre et un message structurés (rien n'est publié)")
    public AiDraftResponse draft(@Valid @RequestBody AiDraftRequest request) {
        return ai.draft(request);
    }

    @GetMapping("/status")
    @Operation(summary = "Moteur utilisé : Claude (clé configurée), Ollama (local) ou modèle de secours")
    public Map<String, Object> status() {
        return Map.of("claude", ai.claudeEnabled(), "api", ai.apiEnabled(), "ollama", ai.ollamaEnabled(), "engine", ai.engine());
    }
}
