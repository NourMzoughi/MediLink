package com.medilink.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.*;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.cloud.config.enabled=false"})
class GatewaySecurityTest {
    @Autowired ApplicationContext context;

    private WebTestClient client() {
        return WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().baseUrl("http://localhost:9000").build();
    }

    @Test void protectedWithoutToken() {
        client().get().uri("/api/events").exchange().expectStatus().isUnauthorized();
    }
    @Test void patientCannotCreateEvent() {
        client().mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))
            .post().uri("/api/events").exchange().expectStatus().isForbidden();
    }
    @Test void bloodMedicalReadsAndWritesFailClosed() {
        for(String role:java.util.List.of("PATIENT","VOLUNTEER")) {
            var requester=client().mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_"+role)));
            requester.get().uri("/api/campagnes/1/dons").exchange().expectStatus().isForbidden();
            requester.get().uri("/api/dons/statistiques").exchange().expectStatus().isForbidden();
            requester.post().uri("/api/campagnes").exchange().expectStatus().isForbidden();
        }
        client().mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_DOCTOR")))
            .post().uri("/api/campagnes/1/dons").exchange().expectStatus().isForbidden();
        client().get().uri("/api/campagnes").exchange().expectStatus().isUnauthorized();
        client().options().uri("/api/campagnes").header("Origin","http://localhost:4200")
            .header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","authorization")
            .exchange().expectStatus().isOk().expectHeader().valueEquals("Access-Control-Allow-Origin","http://localhost:4200");
    }
    @Test void onlyVolunteerCanAccessRecommendationEndpoints() {
        for(String role : java.util.List.of("ADMIN","PATIENT","DOCTOR")){
            var requester=client().mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_"+role)));
            requester.get().uri("/api/missions/preferences").exchange().expectStatus().isForbidden();
            requester.put().uri("/api/missions/preferences").exchange().expectStatus().isForbidden();
            requester.post().uri("/api/missions/recommendations").exchange().expectStatus().isForbidden();
            requester.post().uri("/api/missions/recommendations/availability").exchange().expectStatus().isForbidden();
        }
        client().post().uri("/api/missions/recommendations").exchange().expectStatus().isUnauthorized();
    }
    @Test void angularPreflight() {
        client().options().uri("/api/events").header("Origin", "http://localhost:4200")
            .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "authorization")
            .exchange().expectStatus().isOk().expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:4200");
    }
    @Test void untrustedOriginRejected() {
        client().options().uri("/api/events").header("Origin", "https://example.invalid")
            .header("Access-Control-Request-Method", "GET").exchange().expectStatus().isForbidden();
    }
}
