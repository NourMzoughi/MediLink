package com.medilink.eventvolunteer.client;

import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import feign.Response;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.UUID;

@Profile("user-demo")
public class DemoFeignConfig {
    @Bean
    RequestInterceptor correlation() {
        return request -> request.header("X-Correlation-Id", UUID.randomUUID().toString());
    }

    @Bean
    Logger demoLogger(ObjectMapper mapper) {
        return new Logger() {
            private final org.slf4j.Logger trace = LoggerFactory.getLogger(UserClient.class);

            @Override
            protected void log(String key, String format, Object... args) {
                // Only explicitly selected request and response fields may be logged.
            }

            @Override
            protected void logRequest(String key, Level level, Request request) {
                trace.debug("---> {} {} correlation={}", request.httpMethod(), request.url(),
                        request.headers().get("X-Correlation-Id"));
            }

            @Override
            protected Response logAndRebufferResponse(String methodKey, Level level, Response response, long ms)
                    throws IOException {
                trace.debug("<--- HTTP {} ({} ms) correlation={}", response.status(), ms,
                        response.request().headers().get("X-Correlation-Id"));
                if (response.status() != 200 || response.body() == null) return response;
                byte[] bytes;
                try (var input = response.body().asInputStream()) {
                    bytes = input.readAllBytes();
                }
                try {
                    var user = mapper.readValue(bytes, UserSummary.class);
                    var body = mapper.readTree(bytes);
                    var expected = mapper.createObjectNode();
                    expected.put("id", user.id().longValue());
                    String key = body.path("keycloakId").asString("");
                    expected.put("keycloakId", key);
                    expected.put("firstName", "Demo");
                    expected.put("lastName", "MediLink");
                    expected.put("email", key + "@example.invalid");
                    expected.putNull("phone");
                    expected.put("city", "Tunis");
                    expected.put("role", "VOLUNTEER");
                    expected.put("status", user.status().name());
                    if (key.matches("ml-demo-[0-9a-f-]{36}") && expected.toString().equals(body.toString())) {
                        trace.debug("<--- JSON {}", body);
                    } else {
                        trace.debug("<--- JSON (projection id/status) {}", mapper.writeValueAsString(user));
                    }
                } catch (RuntimeException ignored) {
                    trace.debug("<--- Profil illisible");
                }
                return response.toBuilder().body(bytes).build();
            }
        };
    }
}
