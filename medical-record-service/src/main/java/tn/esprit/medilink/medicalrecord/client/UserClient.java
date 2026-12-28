package tn.esprit.medilink.medicalrecord.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Synchronous call to the User &amp; Profile microservice (resolved through Eureka).
 * A Map is used on purpose so this client keeps working whatever extra fields user-service returns.
 * Expected fields: id, fullName, email, role, status.
 */
@FeignClient(name = "user-service", path = "/internal/directory", configuration = UserClient.DirectoryConfig.class, fallbackFactory = UserClientFallbackFactory.class,
        dismiss404 = true)
public interface UserClient {

    class DirectoryConfig {
        @org.springframework.context.annotation.Bean
        feign.RequestInterceptor directoryKey(
                @org.springframework.beans.factory.annotation.Value("${medilink.directory.key:}") String key) {
            return template -> template.header("X-Directory-Key", key);
        }
    }

    @GetMapping("/{id}")
    Map<String, Object> getUserById(@PathVariable("id") Long id);
}
