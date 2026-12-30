package tn.esprit.medilink.medicalrecord.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    @Override
    public UserClient create(Throwable cause) {
        return id -> {
            log.warn("user-service unavailable for user {}: {}", id, cause.toString());
            return Map.of(RemoteCalls.UNAVAILABLE, true);
        };
    }
}
