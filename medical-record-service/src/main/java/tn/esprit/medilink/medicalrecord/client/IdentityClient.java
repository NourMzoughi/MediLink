package tn.esprit.medilink.medicalrecord.client;

import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "user-service", contextId = "medicalIdentity")
public interface IdentityClient {
    @GetMapping("/internal/users/me")
    Map<String, Object> current(@RequestHeader("Authorization") String bearer);
}
