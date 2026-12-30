package com.healthcare.billing.controller;

import com.healthcare.billing.repository.InvoiceRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
@CrossOrigin(origins = "http://localhost:5173")
public class ChatController {

    private final InvoiceRepository invoiceRepository;

    public ChatController(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    @PostMapping
    public Map<String, String> chat(@RequestBody Map<String, String> request) {

        String message = request.getOrDefault("message", "")
                .toLowerCase(Locale.ROOT);

        if (message.isBlank()) {
            return Map.of("reply", "Veuillez écrire une question.");
        }

        if (message.contains("combien") && message.contains("facture")) {

            long total = invoiceRepository.count();

            return Map.of(
                    "reply",
                    "Vous avez actuellement " + total +
                            " facture(s) enregistrée(s) dans HealthCare."
            );
        }

        return Map.of(
                "reply",
                "Je peux vous aider à consulter les informations de facturation."
        );
    }
}