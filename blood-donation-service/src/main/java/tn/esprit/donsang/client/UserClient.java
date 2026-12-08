package tn.esprit.donsang.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.donsang.dto.UserSummary;

/**
 * Appel synchrone vers user-service pour vérifier que le donneur existe et qu'il est actif.
 * - url vide  -> résolution via Eureka (nom "user-service")
 * - url fixée -> appel direct (ex. http://localhost:8081)
 */
@FeignClient(
        name = "user-service",
        url = "${blood-donation.clients.user-service.url:}"
)
public interface UserClient {

    @GetMapping("${blood-donation.clients.user-service.path:/api/users}/{donneurId}")
    UserSummary getUserById(@PathVariable("donneurId") Long donneurId);
}
