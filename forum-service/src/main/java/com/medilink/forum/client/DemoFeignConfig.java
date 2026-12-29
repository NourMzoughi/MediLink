package com.medilink.forum.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medilink.forum.dto.UserSummary;
import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import feign.Response;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import java.io.IOException;
import java.util.UUID;

/**
 * Journalisation HTTP avec identifiant de corrélation X-Correlation-Id pour le profil de démonstration user-demo.
 */
@Profile("user-demo")
public class DemoFeignConfig {

    @Bean
    RequestInterceptor correlationInterceptor() {
        return request -> request.header("X-Correlation-Id", UUID.randomUUID().toString());
    }

    @Bean
    Logger demoFeignLogger(ObjectMapper mapper) {
        return new Logger() {
            private final org.slf4j.Logger trace = LoggerFactory.getLogger(UserClient.class);

            @Override
            protected void log(String key, String format, Object... args) {
                // Journalisation explicite et maîtrisée dans logRequest / logAndRebufferResponse.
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
                if (response.status() != 200 || response.body() == null) {
                    return response;
                }
                byte[] bytes;
                try (var input = response.body().asInputStream()) {
                    bytes = input.readAllBytes();
                }
                try {
                    UserSummary user = mapper.readValue(bytes, UserSummary.class);
                    trace.debug("<--- JSON (projection id/role/status) {\"id\":{},\"role\":\"{}\",\"status\":\"{}\"}",
                                user.id(), user.role(), user.status());
                } catch (IOException | RuntimeException ignored) {
                    trace.debug("<--- Profil utilisateur illisible");
                }
                return response.toBuilder().body(bytes).build();
            }
        };
    }
}
