package tn.esprit.medilink.medicalrecord.chatbot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tn.esprit.medilink.medicalrecord.dto.ChatRequest;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ChatbotOfflineTest {
    @Test void multilingualDiabetesTerms() {
        assertTrue(ChatbotTools.isDiabetes("diabète"));
        assertTrue(ChatbotTools.isDiabetes("diabetic"));
        assertTrue(ChatbotTools.isDiabetes("diabtic"));
        assertFalse(ChatbotTools.isDiabetes("asthma"));
    }

    @Test void disabledProviderAndLocalRetry() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            int attempt = requests.incrementAndGet();
            byte[] body = (attempt == 1
                    ? "{\"error\":{\"message\":\"Parsing failed\"}}"
                    : "{\"choices\":[{\"message\":{\"content\":\"Fictitious local answer\"}}]}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(attempt == 1 ? 400 : 200, body.length);
            try (var response = exchange.getResponseBody()) {
                response.write(body);
            }
        });
        server.start();
        try {
            var properties = new GroqProperties("synthetic-test", "http://127.0.0.1:" + server.getAddress().getPort(), "local-test");
            var service = new ChatbotService(properties, mock(ChatbotTools.class), new ObjectMapper());
            var request = new ChatRequest("Fictitious question", List.of());
            assertTrue(service.chat(request).reply().contains("not configured"));
            assertEquals(0, requests.get());
            ReflectionTestUtils.setField(service, "enabled", true);
            assertEquals("Fictitious local answer", service.chat(request).reply());
            assertEquals(2, requests.get());
        } finally {
            server.stop(0);
        }
    }
}
