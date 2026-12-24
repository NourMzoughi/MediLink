package com.medilink.forum.client;

import com.medilink.forum.dto.UserSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Étape 8 : appel synchrone vers user-service.
 * - url vide  -> résolution par Eureka (nom "user-service")
 * - url fixée -> appel direct (ex. http://localhost:8081)
 * Le chemin est configurable si user-service expose une autre route.
 */
@FeignClient(name = "user-service", url = "${forum.clients.user-service.url:}")
public interface UserClient {

    @GetMapping("${forum.clients.user-service.path:/api/users}/{id}")
    UserSummary getUserById(@PathVariable("id") Long id);

    /** Étape 11 : retrouver le profil correspondant à l'e-mail du jeton Keycloak. */
    @GetMapping("${forum.clients.user-service.path:/api/users}/email/{email}")
    UserSummary getUserByEmail(@PathVariable("email") String email);
}
