package tn.esprit.medilink.medicalrecord.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Synchronous call to the User &amp; Profile microservice (resolved through Eureka).
 * A Map is used on purpose so this client keeps working whatever extra fields user-service returns.
 * Expected fields: id, firstName, lastName, email, role.
 */
@FeignClient(name = "user-service", path = "/api/users", fallbackFactory = UserClientFallbackFactory.class,
        dismiss404 = true)
public interface UserClient {

    @GetMapping("/{id}")
    Map<String, Object> getUserById(@PathVariable("id") Long id);
}
