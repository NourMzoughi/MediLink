package tn.esprit.medilink.medicalrecord.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
public class AppointmentClientFallbackFactory implements FallbackFactory<AppointmentClient> {

    @Override
    public AppointmentClient create(Throwable cause) {
        return id -> {
            log.warn("appointment-service unavailable for consultation {}: {}", id, cause.toString());
            return Map.of(RemoteCalls.UNAVAILABLE, true);
        };
    }
}
