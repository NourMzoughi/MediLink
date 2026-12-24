package com.medilink.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Étape 10 : test d'intégration de la Gateway (sécurité désactivée).
 * Une vraie requête HTTP traverse la Gateway et arrive sur un faux forum-service :
 * route /api/forum/**, transmission de l'en-tête Authorization et en-têtes CORS pour le front Angular.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false", "medilink.security.enabled=false"})
@AutoConfigureWebTestClient
class GatewayForumRouteTest {

    static FakeForumService forum;

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) throws IOException {
        forum = new FakeForumService();
        // remplace la liste des routes : seule la route du forum, vers le faux service
        registry.add("spring.cloud.gateway.server.webflux.routes[0].id", () -> "forum-service");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].uri", forum::url);
        registry.add("spring.cloud.gateway.server.webflux.routes[0].predicates[0]", () -> "Path=/api/forum/**");
    }

    @AfterAll
    static void stop() {
        forum.stop();
    }

    @Autowired WebTestClient client;

    @Test
    void forumRouteReachesForumService() {
        client.get().uri("/api/forum/categories").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/forum/categories");
        assertThat(forum.calls).anyMatch(c -> c.path().equals("/api/forum/categories"));
    }

    @Test
    void authorizationHeaderIsForwardedToTheForum() {
        client.post().uri("/api/forum/posts").header(HttpHeaders.AUTHORIZATION, "Bearer jeton-de-test")
                .bodyValue("{}").header(HttpHeaders.CONTENT_TYPE, "application/json")
                .exchange().expectStatus().isCreated();
        assertThat(forum.calls).anyMatch(c -> "Bearer jeton-de-test".equals(c.authorization()));
    }

    @Test
    void angularFrontIsAllowedByCors() {
        client.get().uri("/api/forum/categories").header(HttpHeaders.ORIGIN, "http://localhost:4200").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
    }

    @Test
    void unknownPathIsNotRouted() {
        client.get().uri("/api/inconnu").exchange().expectStatus().isNotFound();
    }
}
