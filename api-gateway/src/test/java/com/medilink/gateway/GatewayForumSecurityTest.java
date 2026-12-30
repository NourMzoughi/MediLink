package com.medilink.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Étape 11 : la Gateway vérifie les jetons Keycloak avant de router vers le forum.
 * Le vrai filtre de sécurité et la vraie conversion des rôles Keycloak sont utilisés ;
 * seul le décodage du jeton est simulé.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false", "spring.cloud.config.enabled=false"})
class GatewayForumSecurityTest {

    static FakeForumService forum;

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) throws IOException {
        forum = new FakeForumService();
        registry.add("spring.cloud.gateway.server.webflux.routes[0].id", () -> "forum-service");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].uri", forum::url);
        registry.add("spring.cloud.gateway.server.webflux.routes[0].predicates[0]", () -> "Path=/api/forum/**");
    }

    @AfterAll
    static void stop() {
        forum.stop();
    }

    @org.springframework.boot.test.web.server.LocalServerPort
    int port;
    WebTestClient client;
    @MockitoBean ReactiveJwtDecoder jwtDecoder;

    static Jwt jwt(String token, String username, String... roles) {
        return Jwt.withTokenValue(token).header("alg", "RS256")
                .claim("preferred_username", username).claim("email", username + "@medilink.tn")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
    }

    @BeforeEach
    void tokens() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        when(jwtDecoder.decode(anyString())).thenAnswer(inv -> switch ((String) inv.getArgument(0)) {
            case "patient-token" -> Mono.just(jwt("patient-token", "patient", "PATIENT"));
            case "moderateur-token" -> Mono.just(jwt("moderateur-token", "moderateur", "MODERATOR"));
            case "medecin-token" -> Mono.just(jwt("medecin-token", "medecin", "DOCTOR"));
            default -> Mono.error(new BadJwtException("jeton invalide"));
        });
    }

    @Test
    void readingTheForumRequiresLogin() {
        client.get().uri("/api/forum/posts").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void writingWithoutTokenIsBlockedAtTheGateway() {
        int before = forum.calls.size();
        client.post().uri("/api/forum/posts").header(HttpHeaders.CONTENT_TYPE, "application/json").bodyValue("{}")
                .exchange().expectStatus().isUnauthorized();
        org.assertj.core.api.Assertions.assertThat(forum.calls).hasSize(before);   // jamais arrivé au forum
    }

    @Test
    void invalidTokenIsRejected() {
        client.post().uri("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, "Bearer faux")
                .header(HttpHeaders.CONTENT_TYPE, "application/json").bodyValue("{}")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void validTokenReachesTheForumWithItsHeader() {
        client.post().uri("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, "Bearer medecin-token")
                .header(HttpHeaders.CONTENT_TYPE, "application/json").bodyValue("{}")
                .exchange().expectStatus().isCreated();
        org.assertj.core.api.Assertions.assertThat(forum.calls)
                .anyMatch(c -> "Bearer medecin-token".equals(c.authorization()));
    }

    @Test
    void patientRepliesButCannotCreateADiscussion() {
        int before = forum.calls.size();
        client.post().uri("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, "Bearer patient-token")
                .header(HttpHeaders.CONTENT_TYPE, "application/json").bodyValue("{}")
                .exchange().expectStatus().isForbidden();
        org.assertj.core.api.Assertions.assertThat(forum.calls).hasSize(before);
        client.post().uri("/api/forum/posts/5/comments").header(HttpHeaders.AUTHORIZATION, "Bearer patient-token")
                .header(HttpHeaders.CONTENT_TYPE, "application/json").bodyValue("{}")
                .exchange().expectStatus().isCreated();
    }

    @Test
    void moderationNeedsModeratorRole() {
        client.get().uri("/api/forum/moderation/reports").header(HttpHeaders.AUTHORIZATION, "Bearer patient-token")
                .exchange().expectStatus().isForbidden();
        client.get().uri("/api/forum/moderation/reports").header(HttpHeaders.AUTHORIZATION, "Bearer moderateur-token")
                .exchange().expectStatus().isOk();
    }

    @Test
    void corsPreflightIsNotBlocked() {
        client.method(HttpMethod.OPTIONS).uri("/api/forum/posts")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange().expectStatus().isOk();
    }

    @Test
    void moderatorHasNoGlobalAdminRights() {
        client.get().uri("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer moderateur-token")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void patientReadsCategoriesWithAngularCors() {
        client.get().uri("/api/forum/categories").header(HttpHeaders.AUTHORIZATION, "Bearer patient-token")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200")
                .expectBody().jsonPath("$.path").isEqualTo("/api/forum/categories");
    }
}
