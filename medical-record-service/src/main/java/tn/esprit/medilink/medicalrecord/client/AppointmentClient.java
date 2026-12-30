package tn.esprit.medilink.medicalrecord.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Synchronous call to the Appointment &amp; Consultation microservice.
 * Returns only the consultation identifier.
 */
@FeignClient(name = "rdv-consultation-service", path = "/api/consultations",
        fallbackFactory = AppointmentClientFallbackFactory.class, dismiss404 = true)
public interface AppointmentClient {

    @GetMapping("/{id}/reference")
    Map<String, Object> getConsultationById(@PathVariable("id") Long id);
}
