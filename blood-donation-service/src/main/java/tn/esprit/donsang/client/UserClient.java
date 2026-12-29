package tn.esprit.donsang.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import tn.esprit.donsang.dto.UserSummary;

/**
 * Appel synchrone vers user-service pour vérifier que le donneur existe et qu'il est actif.
 * - url vide  -> résolution via Eureka (nom "user-service")
 * - url fixée -> appel direct (ex. http://localhost:8081)
 */
@FeignClient(
        name = "user-service", configuration = UserClient.DirectoryHeaders.class,
        url = "${blood-donation.clients.user-service.url:}"
)
public interface UserClient {

    class DirectoryHeaders {
        @org.springframework.context.annotation.Bean
        feign.RequestInterceptor directoryHeader(@org.springframework.beans.factory.annotation.Value("${medilink.directory.key:}") String key) {
            return request -> {
                if (!key.isBlank()) request.header("X-Directory-Key", key);
            };
        }
    }

    @GetMapping("${blood-donation.clients.user-service.path:/api/users}/{donneurId}")
    UserSummary getUserById(@PathVariable("donneurId") Long donneurId);

    @GetMapping("/internal/users/me")
    Identity me(@RequestHeader("Authorization") String authorization);

    record Identity(Long id, String keycloakId, String role, String status) {}
}
